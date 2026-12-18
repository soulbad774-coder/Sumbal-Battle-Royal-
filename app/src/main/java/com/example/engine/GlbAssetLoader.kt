package com.example.engine

import android.content.Context
import android.opengl.GLES30
import org.json.JSONObject
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

data class GlbCpuMesh(
    val vertices: FloatArray, // Interleaved 10 floats/vertex: pos(3), norm(3), color(3), roughness(1)
    val vertexCount: Int
)

data class GlbGpuMesh(
    val vao: Int,
    val vbo: Int,
    val vertexCount: Int
)

/**
 * Pure Kotlin glTF 2.0 Binary (.glb) Asset Loader for Android OpenGL ES 3.0.
 * Parses JSON & BIN chunks, reads POSITION / NORMAL / COLOR_0 / indices / PBR roughness,
 * and uploads GPU Vertex Array Objects directly from the assets/models directory.
 */
object GlbAssetLoader {
    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_BIN = 0x004E4942  // "BIN\0"

    fun parseGlb(input: InputStream): GlbCpuMesh {
        val raw = input.readBytes()
        require(raw.size >= 20) { "GLB file too small" }
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)

        val magic = bb.int
        val version = bb.int
        val totalLen = bb.int
        require(magic == GLB_MAGIC && version == 2) { "Unsupported GLB header: magic=$magic ver=$version" }
        require(totalLen <= raw.size) { "Truncated GLB buffer" }

        var jsonText: String? = null
        var binSlice: ByteBuffer? = null

        while (bb.remaining() >= 8) {
            val chunkLen = bb.int
            val chunkType = bb.int
            require(chunkLen >= 0 && chunkLen <= bb.remaining()) { "Invalid GLB chunk size" }
            val startPos = bb.position()
            when (chunkType) {
                CHUNK_JSON -> {
                    val bytes = ByteArray(chunkLen)
                    bb.get(bytes)
                    jsonText = String(bytes, Charsets.UTF_8).trimEnd('\u0000', ' ')
                }
                CHUNK_BIN -> {
                    val dup = bb.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                    dup.limit(startPos + chunkLen)
                    binSlice = dup.slice().order(ByteOrder.LITTLE_ENDIAN)
                    bb.position(startPos + chunkLen)
                }
                else -> bb.position(startPos + chunkLen)
            }
        }

        val root = JSONObject(requireNotNull(jsonText) { "Missing JSON chunk in GLB" })
        val bin = requireNotNull(binSlice) { "Missing BIN chunk in GLB" }

        val bufferViews = root.getJSONArray("bufferViews")
        val accessors = root.getJSONArray("accessors")
        val materials = root.optJSONArray("materials")
        val meshes = root.getJSONArray("meshes")

        val out = WorldMeshBuilder.FloatBufferBuilder(8192)

        for (mIdx in 0 until meshes.length()) {
            val prims = meshes.getJSONObject(mIdx).getJSONArray("primitives")
            for (pIdx in 0 until prims.length()) {
                val prim = prims.getJSONObject(pIdx)
                val attrs = prim.getJSONObject("attributes")
                val posAccIdx = attrs.getInt("POSITION")
                val normAccIdx = attrs.optInt("NORMAL", -1)
                val colAccIdx = attrs.optInt("COLOR_0", -1)
                val idxAccIdx = prim.optInt("indices", -1)

                var roughness = 0.72f
                val matIdx = prim.optInt("material", -1)
                if (matIdx >= 0 && materials != null && matIdx < materials.length()) {
                    val pbr = materials.getJSONObject(matIdx).optJSONObject("pbrMetallicRoughness")
                    if (pbr != null) {
                        roughness = pbr.optDouble("roughnessFactor", 0.72).toFloat()
                    }
                }

                val positions = readVec3Array(accessors, bufferViews, bin, posAccIdx)
                val normals = if (normAccIdx >= 0) readVec3Array(accessors, bufferViews, bin, normAccIdx) else null
                val colors = if (colAccIdx >= 0) readColorArray(accessors, bufferViews, bin, colAccIdx) else null

                if (idxAccIdx >= 0) {
                    val indices = readScalarIndices(accessors, bufferViews, bin, idxAccIdx)
                    for (vi in indices) {
                        emitVertex(out, vi, positions, normals, colors, roughness)
                    }
                } else {
                    val vertCount = positions.size / 3
                    for (vi in 0 until vertCount) {
                        emitVertex(out, vi, positions, normals, colors, roughness)
                    }
                }
            }
        }

        val verts = out.toArray()
        return GlbCpuMesh(verts, verts.size / WorldMeshBuilder.FLOATS_PER_VERTEX)
    }

    private fun emitVertex(
        out: WorldMeshBuilder.FloatBufferBuilder,
        vi: Int,
        pos: FloatArray,
        norm: FloatArray?,
        col: FloatArray?,
        roughness: Float
    ) {
        val p3 = vi * 3
        val px = pos[p3]
        val py = pos[p3 + 1]
        val pz = pos[p3 + 2]
        val nx = if (norm != null) norm[p3] else 0f
        val ny = if (norm != null) norm[p3 + 1] else 1f
        val nz = if (norm != null) norm[p3 + 2] else 0f
        val cr: Float
        val cg: Float
        val cb: Float
        if (col != null) {
            val c4 = vi * 4
            cr = col[c4]
            cg = col[c4 + 1]
            cb = col[c4 + 2]
        } else {
            cr = 0.85f; cg = 0.85f; cb = 0.85f
        }
        out.vertex(px, py, pz, nx, ny, nz, cr, cg, cb, roughness)
    }

    private fun accessorStartOffset(acc: JSONObject, bv: JSONObject): Int =
        bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)

    private fun readVec3Array(
        accessors: org.json.JSONArray,
        bufferViews: org.json.JSONArray,
        bin: ByteBuffer,
        accIdx: Int
    ): FloatArray {
        val acc = accessors.getJSONObject(accIdx)
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val count = acc.getInt("count")
        val stride = bv.optInt("byteStride", 12).coerceAtLeast(12)
        val base = accessorStartOffset(acc, bv)
        val result = FloatArray(count * 3)
        for (i in 0 until count) {
            val off = base + i * stride
            result[i * 3] = bin.getFloat(off)
            result[i * 3 + 1] = bin.getFloat(off + 4)
            result[i * 3 + 2] = bin.getFloat(off + 8)
        }
        return result
    }

    private fun readColorArray(
        accessors: org.json.JSONArray,
        bufferViews: org.json.JSONArray,
        bin: ByteBuffer,
        accIdx: Int
    ): FloatArray {
        val acc = accessors.getJSONObject(accIdx)
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val count = acc.getInt("count")
        val type = acc.optString("type", "VEC4")
        val comps = if (type == "VEC3") 3 else 4
        val compType = acc.getInt("componentType")
        val defaultStride = when (compType) {
            5121 -> comps     // UNSIGNED_BYTE
            5123 -> comps * 2 // UNSIGNED_SHORT
            else -> comps * 4 // FLOAT
        }
        val stride = bv.optInt("byteStride", defaultStride).coerceAtLeast(defaultStride)
        val base = accessorStartOffset(acc, bv)
        val result = FloatArray(count * 4)
        for (i in 0 until count) {
            val off = base + i * stride
            for (c in 0 until comps) {
                val v = when (compType) {
                    5121 -> (bin.get(off + c).toInt() and 0xFF) / 255f
                    5123 -> (bin.getShort(off + c * 2).toInt() and 0xFFFF) / 65535f
                    else -> bin.getFloat(off + c * 4)
                }
                result[i * 4 + c] = v
            }
            if (comps == 3) result[i * 4 + 3] = 1f
        }
        return result
    }

    private fun readScalarIndices(
        accessors: org.json.JSONArray,
        bufferViews: org.json.JSONArray,
        bin: ByteBuffer,
        accIdx: Int
    ): IntArray {
        val acc = accessors.getJSONObject(accIdx)
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val count = acc.getInt("count")
        val compType = acc.getInt("componentType")
        val base = accessorStartOffset(acc, bv)
        val out = IntArray(count)
        for (i in 0 until count) {
            out[i] = when (compType) {
                5121 -> bin.get(base + i).toInt() and 0xFF
                5123 -> bin.getShort(base + i * 2).toInt() and 0xFFFF
                else -> bin.getInt(base + i * 4)
            }
        }
        return out
    }

    fun loadGlbToGpu(context: Context, modelFilename: String): GlbGpuMesh {
        val cpu = context.assets.open("models/$modelFilename").use { parseGlb(it) }
        val vboIds = IntArray(1)
        GLES30.glGenBuffers(1, vboIds, 0)
        val vbo = vboIds[0]
        val fb: FloatBuffer = ByteBuffer.allocateDirect(cpu.vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(cpu.vertices)
        fb.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, cpu.vertices.size * 4, fb, GLES30.GL_STATIC_DRAW)

        val vaoIds = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoIds, 0)
        val vao = vaoIds[0]
        val stride = WorldMeshBuilder.FLOATS_PER_VERTEX * 4
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, stride, 9 * 4)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindVertexArray(0)
        return GlbGpuMesh(vao, vbo, cpu.vertexCount)
    }
}
