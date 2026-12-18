package com.example.engine

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.model.CharacterModelId
import com.example.model.WeaponSkinId
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

class ShowcaseRenderer(
    private val context: Context,
    private val getCharacter: () -> CharacterModelId,
    private val getWeaponSkin: () -> WeaponSkinId,
    private val getExtraYawDeg: () -> Float
) : GLSurfaceView.Renderer {

    private var program = 0
    private var uMvpLoc = -1
    private var uModelLoc = -1
    private var uTintLoc = -1
    private var uCamPosLoc = -1
    private var uSunDirLoc = -1

    private var cylVao = 0; private var cylCount = 0
    private val glbMeshes = HashMap<String, GlbGpuMesh>()
    private var activeVao = 0

    private var width = 1
    private var height = 1
    private var animTime = 0f
    private var lastNs = System.nanoTime()

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        program = createProgram(SHOWCASE_VS, SHOWCASE_FS)
        uMvpLoc = GLES30.glGetUniformLocation(program, "uMVP")
        uModelLoc = GLES30.glGetUniformLocation(program, "uModel")
        uTintLoc = GLES30.glGetUniformLocation(program, "uTint")
        uCamPosLoc = GLES30.glGetUniformLocation(program, "uCamPos")
        uSunDirLoc = GLES30.glGetUniformLocation(program, "uSunDir")

        val cyl = WorldMeshBuilder.buildUnitCylinderMesh()
        cylVao = createWorldVao(uploadVbo(cyl)); cylCount = cyl.size / WorldMeshBuilder.FLOATS_PER_VERTEX

        val models = buildList {
            for (color in listOf("black", "brown", "maroon", "green", "blue")) {
                add("char_pheran_torso_$color.glb")
                add("char_pheran_skirt_$color.glb")
                add("char_arm_$color.glb")
            }
            add("char_head_male.glb")
            add("char_head_female.glb")
            add("char_head_masked.glb")
            add("char_leg_boot.glb")
            add("char_vest.glb")
            add("char_backpack.glb")
            add("weapon_ak47.glb")
            add("weapon_mag_ak.glb")
            add("weapon_m4a1.glb")
            add("weapon_mag_stanag.glb")
            add("weapon_sniper.glb")
        }
        for (name in models) {
            glbMeshes[name] = GlbAssetLoader.loadGlbToGpu(context, name)
        }
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = max(1, w)
        height = max(1, h)
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.06f)
        lastNs = now
        animTime += dt

        GLES30.glClearColor(0.055f, 0.075f, 0.11f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val aspect = width.toFloat() / height.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 42f, aspect, 0.1f, 25f)
        val camX = 0f; val camY = 1.24f; val camZ = 3.10f
        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, 0f, 0.96f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES30.glUseProgram(program)
        GLES30.glUniform3f(uCamPosLoc, camX, camY, camZ)
        GLES30.glUniform3f(uSunDirLoc, 0.55f, 0.72f, 0.65f)
        activeVao = 0

        val ch = getCharacter()
        val skin = getWeaponSkin()
        val (ar, ag, ab) = ch.accentColor
        val (wr, wg, wb) = skin.tint

        val yaw = (animTime * 18f + getExtraYawDeg()) % 360f
        val rad = Math.toRadians(yaw.toDouble()).toFloat()
        val fx = sin(rad); val fz = cos(rad)
        val rx = cos(rad); val rz = -sin(rad)
        val breath = sin(animTime * 2.1f) * 0.014f
        val fabricSway = sin(animTime * 1.9f) * 2.8f

        // Tactical 3D Showcase Pedestal
        drawPart(cylVao, cylCount, 0f, -0.06f, 0f, 1.55f, 0.12f, 1.55f, yaw * 0.5f, 0f, 0f, 0.16f, 0.19f, 0.24f)
        drawPart(cylVao, cylCount, 0f, 0.01f, 0f, 1.38f, 0.03f, 1.38f, yaw * 0.5f, 0f, 0f, ar, ag, ab)

        val shoulderScale = if (ch.gender == "Female") 0.90f else 1.04f
        val colorKey = ch.pheranColorKey

        // Boots & Legs (char_leg_boot.glb)
        val legMesh = glbMeshes["char_leg_boot.glb"]
        if (legMesh != null) {
            drawGlb(legMesh, -rx * 0.13f, 0.0f, -rz * 0.13f, 1f, 1f, 1f, yaw, 0f, 0f, 1f, 1f, 1f)
            drawGlb(legMesh, rx * 0.13f, 0.0f, rz * 0.13f, 1f, 1f, 1f, yaw, 0f, 0f, 1f, 1f, 1f)
        }

        // Embroidered Kashmiri Pheran Torso & Flowing Skirt with subtle fabric physics sway
        val torsoY = 1.08f + breath
        glbMeshes["char_pheran_skirt_$colorKey.glb"]?.let { skirt ->
            drawGlb(skirt, 0f, torsoY - 0.24f, 0f, shoulderScale, 1f, 1f, yaw, fabricSway, fabricSway * 0.5f, 1f, 1f, 1f)
        }
        glbMeshes["char_pheran_torso_$colorKey.glb"]?.let { torso ->
            drawGlb(torso, 0f, torsoY, 0f, shoulderScale, 1f, 1f, yaw, 0f, 0f, 1f, 1f, 1f)
        }
        // Tactical rig vest & backpack over pheran
        glbMeshes["char_vest.glb"]?.let { vest ->
            drawGlb(vest, 0f, torsoY + 0.06f, 0f, shoulderScale * 0.96f, 0.85f, 0.92f, yaw, 0f, 0f, 1f, 1f, 1f)
        }
        glbMeshes["char_backpack.glb"]?.let { pack ->
            drawGlb(pack, -fx * 0.24f, torsoY + 0.05f, -fz * 0.24f, 0.92f, 0.92f, 0.92f, yaw, 0f, 0f, 1f, 1f, 1f)
        }

        // Kashmiri Operator Head (male bearded / female hijab / masked)
        val headY = 1.56f + breath
        glbMeshes["char_head_${ch.headStyle}.glb"]?.let { head ->
            drawGlb(head, 0f, headY, 0f, 1.06f, 1.06f, 1.06f, yaw, sin(animTime * 1.1f) * 3f, 0f, 1f, 1f, 1f)
        }

        // Pheran Sleeves with Tilla cuffs & gloves
        glbMeshes["char_arm_$colorKey.glb"]?.let { arm ->
            drawGlb(arm, rx * 0.25f * shoulderScale + fx * 0.09f, torsoY + 0.16f, rz * 0.25f * shoulderScale + fz * 0.09f, 1f, 1f, 1f, yaw - 18f, -48f, -10f, 1f, 1f, 1f)
            drawGlb(arm, -rx * 0.24f * shoulderScale + fx * 0.14f, torsoY + 0.14f, -rz * 0.24f * shoulderScale + fz * 0.14f, 1f, 1f, 1f, yaw + 35f, -58f, 14f, 1f, 1f, 1f)
        }

        // Realistic 3D Rifle held across chest
        val wName = when (skin) {
            WeaponSkinId.FACTORY_MATTE -> "weapon_m4a1.glb"
            WeaponSkinId.JHELUM_COBALT -> "weapon_sniper.glb"
            else -> "weapon_ak47.glb"
        }
        val magName = if (wName == "weapon_m4a1.glb") "weapon_mag_stanag.glb" else if (wName == "weapon_ak47.glb") "weapon_mag_ak.glb" else null
        val wx = fx * 0.25f + rx * 0.04f
        val wy = torsoY + 0.02f
        val wz = fz * 0.25f + rz * 0.04f
        val wtR = 0.55f + wr * 0.45f; val wtG = 0.55f + wg * 0.45f; val wtB = 0.55f + wb * 0.45f
        glbMeshes[wName]?.let { weap ->
            drawGlb(weap, wx, wy, wz, 1.05f, 1.05f, 1.05f, yaw + 108f, -18f, 10f, wtR, wtG, wtB)
        }
        magName?.let { mn ->
            glbMeshes[mn]?.let { mag ->
                drawGlb(mag, wx, wy, wz, 1.05f, 1.05f, 1.05f, yaw + 108f, -18f, 10f, wtR, wtG, wtB)
            }
        }

        GLES30.glBindVertexArray(0)
        activeVao = 0
    }

    private fun drawGlb(
        mesh: GlbGpuMesh,
        wx: Float, wy: Float, wz: Float,
        sx: Float, sy: Float, sz: Float,
        yawDeg: Float, pitchDeg: Float, rollDeg: Float,
        r: Float, g: Float, b: Float
    ) {
        drawPart(mesh.vao, mesh.vertexCount, wx, wy, wz, sx, sy, sz, yawDeg, pitchDeg, rollDeg, r, g, b)
    }

    private fun drawPart(
        vao: Int, count: Int,
        wx: Float, wy: Float, wz: Float,
        sx: Float, sy: Float, sz: Float,
        yawDeg: Float, pitchDeg: Float, rollDeg: Float,
        r: Float, g: Float, b: Float
    ) {
        if (vao == 0 || count <= 0) return
        if (activeVao != vao) {
            GLES30.glBindVertexArray(vao)
            activeVao = vao
        }
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, wx, wy, wz)
        if (yawDeg != 0f) Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        if (pitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        if (rollDeg != 0f) Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(uTintLoc, r, g, b)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, count)
    }

    private fun createWorldVao(vbo: Int): Int {
        val vaos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        val vao = vaos[0]
        val stride = WorldMeshBuilder.FLOATS_PER_VERTEX * 4
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2); GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glEnableVertexAttribArray(3); GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, stride, 9 * 4)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindVertexArray(0)
        return vao
    }

    private fun uploadVbo(data: FloatArray): Int {
        val bufs = IntArray(1)
        GLES30.glGenBuffers(1, bufs, 0)
        val fb: FloatBuffer = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data)
        fb.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bufs[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, fb, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        return bufs[0]
    }

    private fun createProgram(vsCode: String, fsCode: String): Int {
        val vs = GLES30.glCreateShader(GLES30.GL_VERTEX_SHADER).also { GLES30.glShaderSource(it, vsCode); GLES30.glCompileShader(it) }
        val fs = GLES30.glCreateShader(GLES30.GL_FRAGMENT_SHADER).also { GLES30.glShaderSource(it, fsCode); GLES30.glCompileShader(it) }
        return GLES30.glCreateProgram().also { GLES30.glAttachShader(it, vs); GLES30.glAttachShader(it, fs); GLES30.glLinkProgram(it) }
    }

    companion object {
        private const val SHOWCASE_VS = """#version 300 es
            precision highp float;
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNorm;
            layout(location = 2) in vec3 aColor;
            layout(location = 3) in float aRough;
            uniform mat4 uMVP;
            uniform mat4 uModel;
            out vec3 vWorldPos;
            out vec3 vNorm;
            out vec3 vColor;
            out float vRough;
            void main() {
                vWorldPos = (uModel * vec4(aPos, 1.0)).xyz;
                vNorm = normalize(mat3(uModel) * aNorm);
                vColor = aColor;
                vRough = aRough;
                gl_Position = uMVP * vec4(aPos, 1.0);
            }
        """

        private const val SHOWCASE_FS = """#version 300 es
            precision mediump float;
            in vec3 vWorldPos;
            in vec3 vNorm;
            in vec3 vColor;
            in float vRough;
            uniform vec3 uCamPos;
            uniform vec3 uSunDir;
            uniform vec3 uTint;
            out vec4 fragColor;
            void main() {
                vec3 N = normalize(vNorm);
                vec3 L = normalize(uSunDir);
                vec3 V = normalize(uCamPos - vWorldPos);
                vec3 H = normalize(L + V);
                float ndotl = max(dot(N, L), 0.0);
                float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0);
                float spec = pow(max(dot(N, H), 0.0), mix(72.0, 12.0, vRough)) * (1.0 - vRough);
                vec3 base = vColor * uTint;
                vec3 key = base * (vec3(0.32, 0.36, 0.44) + vec3(1.0, 0.95, 0.88) * ndotl);
                vec3 rimLight = vec3(0.16, 0.56, 0.64) * rim * 0.65;
                vec3 col = key + rimLight + vec3(spec * 0.85);
                fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
            }
        """
    }
}
