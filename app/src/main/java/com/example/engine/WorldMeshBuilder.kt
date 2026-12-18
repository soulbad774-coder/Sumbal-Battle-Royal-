package com.example.engine

import com.example.model.GraphicsQuality
import com.example.world.SumbalWorldData
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Packed vertex format: 10 floats per vertex
 * [0..2] position (x, y, z) in OpenGL space (glX = worldX East, glZ = -worldZ North)
 * [3..5] normal (nx, ny, nz)
 * [6..8] albedo color (r, g, b)
 * [9]    roughness / specular factor (0.05 glossy glass/metal -> 0.95 matte earth/foliage)
 */
object WorldMeshBuilder {
    const val FLOATS_PER_VERTEX = 10

    private fun glZ(worldZ: Float): Float = -worldZ

    class FloatBufferBuilder(initialCapacityFloats: Int = 16384) {
        private var data = FloatArray(initialCapacityFloats)
        var size = 0
            private set

        private fun ensure(extra: Int) {
            if (size + extra > data.size) {
                var newCap = data.size * 2
                while (newCap < size + extra) newCap *= 2
                data = data.copyOf(newCap)
            }
        }

        fun vertex(
            x: Float, y: Float, z: Float,
            nx: Float, ny: Float, nz: Float,
            r: Float, g: Float, b: Float,
            rough: Float = 0.78f
        ) {
            ensure(FLOATS_PER_VERTEX)
            data[size++] = x
            data[size++] = y
            data[size++] = z
            data[size++] = nx
            data[size++] = ny
            data[size++] = nz
            data[size++] = r
            data[size++] = g
            data[size++] = b
            data[size++] = rough
        }

        fun quad(
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            x3: Float, y3: Float, z3: Float,
            x4: Float, y4: Float, z4: Float,
            r: Float, g: Float, b: Float,
            rough: Float = 0.78f
        ) {
            val ux = x2 - x1; val uy = y2 - y1; val uz = z2 - z1
            val vx = x3 - x1; val vy = y3 - y1; val vz = z3 - z1
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
            nx /= len; ny /= len; nz /= len

            vertex(x1, y1, z1, nx, ny, nz, r, g, b, rough)
            vertex(x2, y2, z2, nx, ny, nz, r, g, b, rough)
            vertex(x3, y3, z3, nx, ny, nz, r, g, b, rough)

            vertex(x1, y1, z1, nx, ny, nz, r, g, b, rough)
            vertex(x3, y3, z3, nx, ny, nz, r, g, b, rough)
            vertex(x4, y4, z4, nx, ny, nz, r, g, b, rough)
        }

        fun upwardQuad(
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            x3: Float, y3: Float, z3: Float,
            x4: Float, y4: Float, z4: Float,
            r: Float, g: Float, b: Float,
            rough: Float = 0.78f
        ) {
            val ux = x2 - x1; val uy = y2 - y1; val uz = z2 - z1
            val vx = x3 - x1; val vy = y3 - y1; val vz = z3 - z1
            val ny = uz * vx - ux * vz
            if (ny >= 0f) {
                quad(x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, r, g, b, rough)
            } else {
                quad(x1, y1, z1, x4, y4, z4, x3, y3, z3, x2, y2, z2, r, g, b, rough)
            }
        }

        fun box(
            cx: Float, cy: Float, cz: Float,
            sx: Float, sy: Float, sz: Float,
            r: Float, g: Float, b: Float,
            rough: Float = 0.72f
        ) {
            val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
            val x0 = cx - hx; val x1 = cx + hx
            val y0 = cy - hy; val y1 = cy + hy
            val z0 = cz - hz; val z1 = cz + hz
            quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, rough)
            quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r * 0.94f, g * 0.94f, b * 0.94f, rough)
            quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.88f, g * 0.88f, b * 0.88f, rough)
            quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r * 0.90f, g * 0.90f, b * 0.90f, rough)
            quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, min(1f, r * 1.06f), min(1f, g * 1.06f), min(1f, b * 1.06f), rough)
            quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.7f, g * 0.7f, b * 0.7f, rough)
        }

        fun pyramid(
            cx: Float, baseY: Float, cz: Float,
            sx: Float, height: Float, sz: Float,
            r: Float, g: Float, b: Float,
            rough: Float = 0.8f
        ) {
            val hx = sx * 0.5f; val hz = sz * 0.5f
            val tx = cx; val ty = baseY + height; val tz = cz
            val x0 = cx - hx; val x1 = cx + hx
            val z0 = cz - hz; val z1 = cz + hz
            tri(x0, baseY, z1, x1, baseY, z1, tx, ty, tz, r, g, b, rough)
            tri(x1, baseY, z1, x1, baseY, z0, tx, ty, tz, r * 0.92f, g * 0.92f, b * 0.92f, rough)
            tri(x1, baseY, z0, x0, baseY, z0, tx, ty, tz, r * 0.86f, g * 0.86f, b * 0.86f, rough)
            tri(x0, baseY, z0, x0, baseY, z1, tx, ty, tz, r * 0.90f, g * 0.90f, b * 0.90f, rough)
        }

        fun cylinder(
            cx: Float, baseY: Float, cz: Float,
            radiusBottom: Float, radiusTop: Float, height: Float,
            segments: Int,
            r: Float, g: Float, b: Float,
            rough: Float = 0.72f,
            capTop: Boolean = true,
            capBottom: Boolean = true
        ) {
            val topY = baseY + height
            val step = (2f * PI.toFloat()) / segments
            for (i in 0 until segments) {
                val a0 = i * step
                val a1 = (i + 1) * step
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)

                val bx0 = cx + c0 * radiusBottom; val bz0 = cz + s0 * radiusBottom
                val bx1 = cx + c1 * radiusBottom; val bz1 = cz + s1 * radiusBottom
                val tx0 = cx + c0 * radiusTop; val tz0 = cz + s0 * radiusTop
                val tx1 = cx + c1 * radiusTop; val tz1 = cz + s1 * radiusTop

                // Smooth outward normals
                vertex(bx0, baseY, bz0, c0, 0.15f, s0, r, g, b, rough)
                vertex(bx1, baseY, bz1, c1, 0.15f, s1, r, g, b, rough)
                vertex(tx1, topY, tz1, c1, 0.15f, s1, min(1f, r * 1.05f), min(1f, g * 1.05f), min(1f, b * 1.05f), rough)

                vertex(bx0, baseY, bz0, c0, 0.15f, s0, r, g, b, rough)
                vertex(tx1, topY, tz1, c1, 0.15f, s1, min(1f, r * 1.05f), min(1f, g * 1.05f), min(1f, b * 1.05f), rough)
                vertex(tx0, topY, tz0, c0, 0.15f, s0, min(1f, r * 1.05f), min(1f, g * 1.05f), min(1f, b * 1.05f), rough)

                if (capTop && radiusTop > 0.001f) {
                    vertex(cx, topY, cz, 0f, 1f, 0f, r * 1.06f, g * 1.06f, b * 1.06f, rough)
                    vertex(tx0, topY, tz0, 0f, 1f, 0f, r * 1.06f, g * 1.06f, b * 1.06f, rough)
                    vertex(tx1, topY, tz1, 0f, 1f, 0f, r * 1.06f, g * 1.06f, b * 1.06f, rough)
                }
                if (capBottom && radiusBottom > 0.001f) {
                    vertex(cx, baseY, cz, 0f, -1f, 0f, r * 0.72f, g * 0.72f, b * 0.72f, rough)
                    vertex(bx1, baseY, bz1, 0f, -1f, 0f, r * 0.72f, g * 0.72f, b * 0.72f, rough)
                    vertex(bx0, baseY, bz0, 0f, -1f, 0f, r * 0.72f, g * 0.72f, b * 0.72f, rough)
                }
            }
        }

        fun dome(
            cx: Float, baseY: Float, cz: Float,
            radius: Float, height: Float,
            segments: Int, rings: Int,
            r: Float, g: Float, b: Float,
            rough: Float = 0.75f
        ) {
            val azStep = (2f * PI.toFloat()) / segments
            val polStep = (0.5f * PI.toFloat()) / rings
            for (ring in 0 until rings) {
                val p0 = ring * polStep
                val p1 = (ring + 1) * polStep
                val y0 = baseY + sin(p0) * height
                val y1 = baseY + sin(p1) * height
                val r0 = cos(p0) * radius
                val r1 = cos(p1) * radius
                val shade0 = 0.86f + 0.14f * (ring.toFloat() / rings)
                val shade1 = 0.86f + 0.14f * ((ring + 1).toFloat() / rings)

                for (seg in 0 until segments) {
                    val a0 = seg * azStep
                    val a1 = (seg + 1) * azStep
                    val c0 = cos(a0); val s0 = sin(a0)
                    val c1 = cos(a1); val s1 = sin(a1)

                    val x00 = cx + c0 * r0; val z00 = cz + s0 * r0
                    val x10 = cx + c1 * r0; val z10 = cz + s1 * r0
                    val x01 = cx + c0 * r1; val z01 = cz + s0 * r1
                    val x11 = cx + c1 * r1; val z11 = cz + s1 * r1

                    val nx00 = c0 * cos(p0); val ny00 = sin(p0); val nz00 = s0 * cos(p0)
                    val nx10 = c1 * cos(p0); val ny10 = sin(p0); val nz10 = s1 * cos(p0)
                    val nx01 = c0 * cos(p1); val ny01 = sin(p1); val nz01 = s0 * cos(p1)
                    val nx11 = c1 * cos(p1); val ny11 = sin(p1); val nz11 = s1 * cos(p1)

                    vertex(x00, y0, z00, nx00, ny00, nz00, min(1f, r * shade0), min(1f, g * shade0), min(1f, b * shade0), rough)
                    vertex(x10, y0, z10, nx10, ny10, nz10, min(1f, r * shade0), min(1f, g * shade0), min(1f, b * shade0), rough)
                    vertex(x11, y1, z11, nx11, ny11, nz11, min(1f, r * shade1), min(1f, g * shade1), min(1f, b * shade1), rough)

                    if (ring < rings - 1) {
                        vertex(x00, y0, z00, nx00, ny00, nz00, min(1f, r * shade0), min(1f, g * shade0), min(1f, b * shade0), rough)
                        vertex(x11, y1, z11, nx11, ny11, nz11, min(1f, r * shade1), min(1f, g * shade1), min(1f, b * shade1), rough)
                        vertex(x01, y1, z01, nx01, ny01, nz01, min(1f, r * shade1), min(1f, g * shade1), min(1f, b * shade1), rough)
                    }
                }
            }
        }

        fun sphere(
            cx: Float, cy: Float, cz: Float,
            radius: Float,
            segments: Int = 12, rings: Int = 8,
            r: Float = 1f, g: Float = 1f, b: Float = 1f,
            rough: Float = 0.55f
        ) {
            val azStep = (2f * PI.toFloat()) / segments
            val polStep = PI.toFloat() / rings
            for (ring in 0 until rings) {
                val p0 = -0.5f * PI.toFloat() + ring * polStep
                val p1 = -0.5f * PI.toFloat() + (ring + 1) * polStep
                val y0 = cy + sin(p0) * radius
                val y1 = cy + sin(p1) * radius
                val r0 = cos(p0) * radius
                val r1 = cos(p1) * radius
                for (seg in 0 until segments) {
                    val a0 = seg * azStep
                    val a1 = (seg + 1) * azStep
                    val c0 = cos(a0); val s0 = sin(a0)
                    val c1 = cos(a1); val s1 = sin(a1)

                    val nx00 = c0 * cos(p0); val ny00 = sin(p0); val nz00 = s0 * cos(p0)
                    val nx10 = c1 * cos(p0); val ny10 = sin(p0); val nz10 = s1 * cos(p0)
                    val nx01 = c0 * cos(p1); val ny01 = sin(p1); val nz01 = s0 * cos(p1)
                    val nx11 = c1 * cos(p1); val ny11 = sin(p1); val nz11 = s1 * cos(p1)

                    vertex(cx + c0 * r0, y0, cz + s0 * r0, nx00, ny00, nz00, r, g, b, rough)
                    vertex(cx + c1 * r0, y0, cz + s1 * r0, nx10, ny10, nz10, r, g, b, rough)
                    vertex(cx + c1 * r1, y1, cz + s1 * r1, nx11, ny11, nz11, r, g, b, rough)

                    vertex(cx + c0 * r0, y0, cz + s0 * r0, nx00, ny00, nz00, r, g, b, rough)
                    vertex(cx + c1 * r1, y1, cz + s1 * r1, nx11, ny11, nz11, r, g, b, rough)
                    vertex(cx + c0 * r1, y1, cz + s0 * r1, nx01, ny01, nz01, r, g, b, rough)
                }
            }
        }

        fun tri(
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            x3: Float, y3: Float, z3: Float,
            r: Float, g: Float, b: Float,
            rough: Float = 0.8f
        ) {
            val ux = x2 - x1; val uy = y2 - y1; val uz = z2 - z1
            val vx = x3 - x1; val vy = y3 - y1; val vz = z3 - z1
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
            nx /= len; ny /= len; nz /= len
            vertex(x1, y1, z1, nx, ny, nz, r, g, b, rough)
            vertex(x2, y2, z2, nx, ny, nz, r, g, b, rough)
            vertex(x3, y3, z3, nx, ny, nz, r, g, b, rough)
        }

        fun toArray(): FloatArray = data.copyOf(size)
    }

    fun buildTerrainMesh(quality: GraphicsQuality): FloatArray {
        val b = FloatBufferBuilder(160000)
        val grid = quality.terrainResolution
        val span = 2250f
        val step = span / grid
        val start = -span * 0.5f

        fun terrainColorAt(x: Float, z: Float, h: Float): Triple<Float, Float, Float> {
            val distFromCenter = sqrt(x * x + z * z)
            if (SumbalWorldData.isInsidePlayground(x, z)) {
                return Triple(0.16f, 0.50f, 0.20f)
            }
            if (h < -0.25f) {
                return Triple(0.42f, 0.37f, 0.28f)
            }
            if (distFromCenter > SumbalWorldData.MAP_RADIUS_METERS - 2.5f && distFromCenter < SumbalWorldData.MAP_RADIUS_METERS + 3.5f) {
                return Triple(0.84f, 0.22f, 0.16f)
            }
            val patch = (sin(x * 0.032f) * cos(z * 0.028f) + 1f) * 0.5f
            val field = (sin((x + z) * 0.015f) + 1f) * 0.5f
            return if (h > 5.5f) {
                Triple(0.28f + patch * 0.09f, 0.42f + patch * 0.07f, 0.19f + field * 0.03f)
            } else {
                Triple(0.21f + patch * 0.08f + field * 0.04f, 0.43f + patch * 0.11f, 0.17f + patch * 0.04f)
            }
        }

        fun smoothNormal(x: Float, z: Float): Triple<Float, Float, Float> {
            val eps = 2.5f
            val hL = SumbalWorldData.getRawTerrainHeight(x - eps, z)
            val hR = SumbalWorldData.getRawTerrainHeight(x + eps, z)
            val hD = SumbalWorldData.getRawTerrainHeight(x, z - eps)
            val hU = SumbalWorldData.getRawTerrainHeight(x, z + eps)
            val nx = hL - hR
            val ny = 2f * eps
            val nz = hU - hD // glZ = -z
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.001f)
            return Triple(nx / len, ny / len, nz / len)
        }

        for (iz in 0 until grid) {
            val z0 = start + iz * step
            val z1 = z0 + step
            for (ix in 0 until grid) {
                val x0 = start + ix * step
                val x1 = x0 + step
                val h00 = SumbalWorldData.getRawTerrainHeight(x0, z0)
                val h10 = SumbalWorldData.getRawTerrainHeight(x1, z0)
                val h11 = SumbalWorldData.getRawTerrainHeight(x1, z1)
                val h01 = SumbalWorldData.getRawTerrainHeight(x0, z1)

                val n00 = smoothNormal(x0, z0)
                val n10 = smoothNormal(x1, z0)
                val n11 = smoothNormal(x1, z1)
                val n01 = smoothNormal(x0, z1)

                val c00 = terrainColorAt(x0, z0, h00)
                val c10 = terrainColorAt(x1, z0, h10)
                val c11 = terrainColorAt(x1, z1, h11)
                val c01 = terrainColorAt(x0, z1, h01)

                // Upward-facing smooth terrain triangles (CCW looking from +Y)
                b.vertex(x0, h00, glZ(z0), n00.first, n00.second, n00.third, c00.first, c00.second, c00.third, 0.94f)
                b.vertex(x1, h10, glZ(z0), n10.first, n10.second, n10.third, c10.first, c10.second, c10.third, 0.94f)
                b.vertex(x1, h11, glZ(z1), n11.first, n11.second, n11.third, c11.first, c11.second, c11.third, 0.94f)

                b.vertex(x0, h00, glZ(z0), n00.first, n00.second, n00.third, c00.first, c00.second, c00.third, 0.94f)
                b.vertex(x1, h11, glZ(z1), n11.first, n11.second, n11.third, c11.first, c11.second, c11.third, 0.94f)
                b.vertex(x0, h01, glZ(z1), n01.first, n01.second, n01.third, c01.first, c01.second, c01.third, 0.94f)
            }
        }

        // Distant Kashmir Himalayan snow-capped multi-ridge backdrop ring
        val peaks = 44
        val innerR = 1280f
        val outerR = 1920f
        for (i in 0 until peaks) {
            val a0 = (i.toFloat() / peaks) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / peaks) * 2f * PI.toFloat()
            val aMid = (a0 + a1) * 0.5f
            val peakH = 155f + 145f * abs(sin(i * 1.7f + 0.4f))
            val x0 = cos(a0) * innerR; val z0 = glZ(sin(a0) * innerR)
            val x1 = cos(a1) * innerR; val z1 = glZ(sin(a1) * innerR)
            val xm = cos(aMid) * outerR; val zm = glZ(sin(aMid) * outerR)
            b.tri(x0, -2f, z0, x1, -2f, z1, xm, peakH, zm, 0.28f, 0.34f, 0.42f, 0.95f)
            b.tri(
                (x0 + xm) * 0.5f, peakH * 0.54f, (z0 + zm) * 0.5f,
                (x1 + xm) * 0.5f, peakH * 0.54f, (z1 + zm) * 0.5f,
                xm, peakH, zm,
                0.88f, 0.92f, 0.96f, 0.65f
            )
        }

        // Playgrounds field lines (Khumani Cricket pitch + Inderkote goals)
        for (pg in SumbalWorldData.playgrounds) {
            val py = SumbalWorldData.getRawTerrainHeight(pg.cx, pg.cz) + 0.08f
            if (pg.isCricket) {
                b.upwardQuad(
                    pg.cx - 2.2f, py, glZ(pg.cz - 11f),
                    pg.cx - 2.2f, py, glZ(pg.cz + 11f),
                    pg.cx + 2.2f, py, glZ(pg.cz + 11f),
                    pg.cx + 2.2f, py, glZ(pg.cz - 11f),
                    0.72f, 0.60f, 0.42f, 0.9f
                )
            } else {
                b.cylinder(pg.cx - pg.halfW + 4f, py, glZ(pg.cz - 3.6f), 0.12f, 0.12f, 2.4f, 6, 0.94f, 0.94f, 0.94f, 0.35f)
                b.cylinder(pg.cx - pg.halfW + 4f, py, glZ(pg.cz + 3.6f), 0.12f, 0.12f, 2.4f, 6, 0.94f, 0.94f, 0.94f, 0.35f)
                b.box(pg.cx - pg.halfW + 4f, py + 2.4f, glZ(pg.cz), 0.2f, 0.2f, 7.2f, 0.94f, 0.94f, 0.94f, 0.35f)
                b.cylinder(pg.cx + pg.halfW - 4f, py, glZ(pg.cz - 3.6f), 0.12f, 0.12f, 2.4f, 6, 0.94f, 0.94f, 0.94f, 0.35f)
                b.cylinder(pg.cx + pg.halfW - 4f, py, glZ(pg.cz + 3.6f), 0.12f, 0.12f, 2.4f, 6, 0.94f, 0.94f, 0.94f, 0.35f)
                b.box(pg.cx + pg.halfW - 4f, py + 2.4f, glZ(pg.cz), 0.2f, 0.2f, 7.2f, 0.94f, 0.94f, 0.94f, 0.35f)
            }
        }
        return b.toArray()
    }

    fun buildRoadsAndBridgesMesh(): FloatArray {
        val b = FloatBufferBuilder(60000)
        for (road in SumbalWorldData.roads) {
            val dx = road.x2 - road.x1
            val dz = road.z2 - road.z1
            val len = sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
            val nx = -dz / len
            val nz = dx / len
            val hw = road.width * 0.5f

            val segs = max(1, (len / 22f).toInt())
            for (i in 0 until segs) {
                val t0 = i.toFloat() / segs
                val t1 = (i + 1).toFloat() / segs
                val sx0 = road.x1 + dx * t0
                val sz0 = road.z1 + dz * t0
                val sx1 = road.x1 + dx * t1
                val sz1 = road.z1 + dz * t1

                val y0 = if (road.isBridge) 2.62f else SumbalWorldData.getRawTerrainHeight(sx0, sz0) + 0.10f
                val y1 = if (road.isBridge) 2.62f else SumbalWorldData.getRawTerrainHeight(sx1, sz1) + 0.10f

                val isAlley = road.roadClass == SumbalWorldData.RoadClass.RESIDENTIAL || road.roadClass == SumbalWorldData.RoadClass.ALLEY
                val col = if (isAlley) Triple(0.30f, 0.28f, 0.26f) else Triple(0.16f, 0.17f, 0.19f)

                // Raised concrete curb shoulders on primary/secondary roads
                if (!isAlley && !road.isBridge) {
                    val sh = hw + 0.7f
                    b.upwardQuad(
                        sx0 - nx * sh, y0 - 0.03f, glZ(sz0 - nz * sh),
                        sx1 - nx * sh, y1 - 0.03f, glZ(sz1 - nz * sh),
                        sx1 + nx * sh, y1 - 0.03f, glZ(sz1 + nz * sh),
                        sx0 + nx * sh, y0 - 0.03f, glZ(sz0 + nz * sh),
                        0.42f, 0.41f, 0.39f, 0.88f
                    )
                }

                b.upwardQuad(
                    sx0 - nx * hw, y0, glZ(sz0 - nz * hw),
                    sx1 - nx * hw, y1, glZ(sz1 - nz * hw),
                    sx1 + nx * hw, y1, glZ(sz1 + nz * hw),
                    sx0 + nx * hw, y0, glZ(sz0 + nz * hw),
                    col.first, col.second, col.third, 0.56f
                )

                if (i % 2 == 0 && road.width >= 7f) {
                    val lw = 0.16f
                    b.upwardQuad(
                        sx0 - nx * lw, y0 + 0.03f, glZ(sz0 - nz * lw),
                        sx1 - nx * lw, y1 + 0.03f, glZ(sz1 - nz * lw),
                        sx1 + nx * lw, y1 + 0.03f, glZ(sz1 + nz * lw),
                        sx0 + nx * lw, y0 + 0.03f, glZ(sz0 + nz * lw),
                        0.90f, 0.78f, 0.28f, 0.45f
                    )
                }

                if (road.isBridge) {
                    val midX = (sx0 + sx1) * 0.5f
                    val midZ = (sz0 + sz1) * 0.5f
                    b.box(midX - nx * (hw + 0.3f), 3.1f, glZ(midZ - nz * (hw + 0.3f)), 0.55f, 1.0f, len / segs, 0.65f, 0.64f, 0.62f, 0.75f)
                    b.box(midX + nx * (hw + 0.3f), 3.1f, glZ(midZ + nz * (hw + 0.3f)), 0.55f, 1.0f, len / segs, 0.65f, 0.64f, 0.62f, 0.75f)
                    if (i % 2 == 0) {
                        b.cylinder(midX - nx * (hw - 0.8f), -2.2f, glZ(midZ - nz * (hw - 0.8f)), 0.65f, 0.55f, 4.8f, 8, 0.50f, 0.48f, 0.46f, 0.88f)
                        b.cylinder(midX + nx * (hw - 0.8f), -2.2f, glZ(midZ + nz * (hw - 0.8f)), 0.65f, 0.55f, 4.8f, 8, 0.50f, 0.48f, 0.46f, 0.88f)
                    }
                }
            }
        }
        return b.toArray()
    }

    fun buildWaterMesh(): FloatArray {
        val b = FloatBufferBuilder(24000)
        val waterY = -0.15f

        fun addWaterRibbon(pts: List<SumbalWorldData.WaterSplinePoint>, r: Float, g: Float, bl: Float) {
            for (i in 0 until pts.size - 1) {
                val p0 = pts[i]
                val p1 = pts[i + 1]
                val dx = p1.x - p0.x
                val dz = p1.z - p0.z
                val len = sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
                val nx = -dz / len
                val nz = dx / len
                val w0 = p0.halfWidth + 4f
                val w1 = p1.halfWidth + 4f
                b.upwardQuad(
                    p0.x - nx * w0, waterY, glZ(p0.z - nz * w0),
                    p1.x - nx * w1, waterY, glZ(p1.z - nz * w1),
                    p1.x + nx * w1, waterY, glZ(p1.z + nz * w1),
                    p0.x + nx * w0, waterY, glZ(p0.z + nz * w0),
                    r, g, bl, 0.06f
                )
            }
        }

        fun addLakeFan(cx: Float, cz: Float, rx: Float, rz: Float, r: Float, g: Float, bl: Float) {
            val segs = 32
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
                val x1 = cx + cos(a0) * rx
                val z1 = glZ(cz + sin(a0) * rz)
                val x2 = cx + cos(a1) * rx
                val z2 = glZ(cz + sin(a1) * rz)
                val ux = x1 - cx; val uz = z1 - glZ(cz)
                val vx = x2 - cx; val vz = z2 - glZ(cz)
                if (uz * vx - ux * vz >= 0f) {
                    b.tri(cx, waterY, glZ(cz), x1, waterY, z1, x2, waterY, z2, r, g, bl, 0.05f)
                } else {
                    b.tri(cx, waterY, glZ(cz), x2, waterY, z2, x1, waterY, z1, r, g, bl, 0.05f)
                }
            }
        }

        addWaterRibbon(SumbalWorldData.jhelumRiverPoints, 0.07f, 0.36f, 0.45f)
        addWaterRibbon(SumbalWorldData.willowCanalPoints, 0.09f, 0.40f, 0.40f)
        addWaterRibbon(SumbalWorldData.swDrainagePoints, 0.08f, 0.36f, 0.42f)
        addLakeFan(SumbalWorldData.CHINAR_LAKE_CX, SumbalWorldData.CHINAR_LAKE_CZ, SumbalWorldData.CHINAR_LAKE_RX, SumbalWorldData.CHINAR_LAKE_RZ, 0.07f, 0.35f, 0.44f)
        addLakeFan(SumbalWorldData.SUMBAL_LAKE_CX, SumbalWorldData.SUMBAL_LAKE_CZ, SumbalWorldData.SUMBAL_LAKE_RX, SumbalWorldData.SUMBAL_LAKE_RZ, 0.06f, 0.33f, 0.42f)

        return b.toArray()
    }

    /**
     * Builds all 750 buildings with concrete foundations, glossy reflective window panes,
     * overhanging pitched Kashmiri roofs, smooth mosque domes & cylindrical minarets,
     * doorways, G+1 floors and staircases.
     */
    fun buildBuildingsMesh(): FloatArray {
        val b = FloatBufferBuilder(580000)
        val wallThick = 0.32f

        for (bld in SumbalWorldData.buildings) {
            if (bld.landmarkName == "Watchtower Cross") {
                // Rendered via dedicated detailed bld_watchtower.glb 3D model
                b.box(bld.cx, bld.baseY + 0.08f, glZ(bld.cz), bld.width + 0.6f, 0.16f, bld.depth + 0.6f, 0.42f, 0.40f, 0.38f, 0.88f)
                continue
            }
            val y0 = bld.baseY
            val fh = bld.floorHeight

            // Concrete plinth / foundation step + ground floor slab
            b.box(bld.cx, y0 + 0.10f, glZ(bld.cz), bld.width + 0.35f, 0.22f, bld.depth + 0.35f, 0.40f, 0.39f, 0.38f, 0.88f)

            val buildDetailedCutouts = bld.majorInterior && !bld.isProvisionalPlacement || (bld.floors == 2 && bld.category != SumbalWorldData.BuildingCategory.RESIDENTIAL_HOUSE)

            if (buildDetailedCutouts) {
                for (floorIdx in 0 until bld.floors) {
                    val fy = y0 + floorIdx * fh
                    val isGround = floorIdx == 0

                    fun buildSegmentedWall(
                        centerX: Float, centerZ: Float, span: Float,
                        isHorizontal: Boolean, facing: SumbalWorldData.WallFacing
                    ) {
                        val hasDoor = isGround && bld.doorFacing == facing
                        val openW = 2.0f
                        val sideLen = ((span - openW) * 0.5f).coerceAtLeast(0.6f)

                        if (isHorizontal) {
                            val leftX = centerX - (openW * 0.5f + sideLen * 0.5f)
                            val rightX = centerX + (openW * 0.5f + sideLen * 0.5f)
                            b.box(leftX, fy + fh * 0.5f, glZ(centerZ), sideLen, fh, wallThick, bld.wallR, bld.wallG, bld.wallB, 0.78f)
                            b.box(rightX, fy + fh * 0.5f, glZ(centerZ), sideLen, fh, wallThick, bld.wallR, bld.wallG, bld.wallB, 0.78f)
                            // Architectural window shutters / glass on flanks if wide enough
                            if (sideLen > 2.4f) {
                                b.box(leftX, fy + 1.55f, glZ(centerZ), 1.15f, 1.05f, wallThick + 0.06f, 0.14f, 0.22f, 0.28f, 0.08f)
                                b.box(rightX, fy + 1.55f, glZ(centerZ), 1.15f, 1.05f, wallThick + 0.06f, 0.14f, 0.22f, 0.28f, 0.08f)
                            }
                            if (hasDoor) {
                                val lintelH = (fh - 2.2f).coerceAtLeast(0.4f)
                                b.box(centerX, fy + 2.2f + lintelH * 0.5f, glZ(centerZ), openW, lintelH, wallThick, bld.wallR * 0.92f, bld.wallG * 0.92f, bld.wallB * 0.92f, 0.78f)
                                b.box(centerX, fy + 2.22f, glZ(centerZ), openW + 0.18f, 0.14f, wallThick + 0.14f, 0.28f, 0.18f, 0.12f, 0.65f)
                            } else {
                                b.box(centerX, fy + 0.5f, glZ(centerZ), openW, 1.0f, wallThick, bld.wallR, bld.wallG, bld.wallB, 0.78f)
                                val topH = (fh - 2.1f).coerceAtLeast(0.4f)
                                b.box(centerX, fy + 2.1f + topH * 0.5f, glZ(centerZ), openW, topH, wallThick, bld.wallR, bld.wallG, bld.wallB, 0.78f)
                            }
                        } else {
                            val topZ = centerZ - (openW * 0.5f + sideLen * 0.5f)
                            val botZ = centerZ + (openW * 0.5f + sideLen * 0.5f)
                            b.box(centerX, fy + fh * 0.5f, glZ(topZ), wallThick, fh, sideLen, bld.wallR, bld.wallG, bld.wallB, 0.78f)
                            b.box(centerX, fy + fh * 0.5f, glZ(botZ), wallThick, fh, sideLen, bld.wallR, bld.wallG, bld.wallB, 0.78f)
                            if (sideLen > 2.4f) {
                                b.box(centerX, fy + 1.55f, glZ(topZ), wallThick + 0.06f, 1.05f, 1.15f, 0.14f, 0.22f, 0.28f, 0.08f)
                                b.box(centerX, fy + 1.55f, glZ(botZ), wallThick + 0.06f, 1.05f, 1.15f, 0.14f, 0.22f, 0.28f, 0.08f)
                            }
                            if (hasDoor) {
                                val lintelH = (fh - 2.2f).coerceAtLeast(0.4f)
                                b.box(centerX, fy + 2.2f + lintelH * 0.5f, glZ(centerZ), wallThick, lintelH, openW, bld.wallR * 0.92f, bld.wallG * 0.92f, bld.wallB * 0.92f, 0.78f)
                                b.box(centerX, fy + 2.22f, glZ(centerZ), wallThick + 0.14f, 0.14f, openW + 0.18f, 0.28f, 0.18f, 0.12f, 0.65f)
                            } else {
                                b.box(centerX, fy + 0.5f, glZ(centerZ), wallThick, 1.0f, openW, bld.wallR, bld.wallG, bld.wallB, 0.78f)
                                val topH = (fh - 2.1f).coerceAtLeast(0.4f)
                                b.box(centerX, fy + 2.1f + topH * 0.5f, glZ(centerZ), wallThick, topH, openW, bld.wallR, bld.wallG, bld.wallB, 0.78f)
                            }
                        }
                    }

                    buildSegmentedWall(bld.cx, bld.maxZ, bld.width, true, SumbalWorldData.WallFacing.NORTH)
                    buildSegmentedWall(bld.cx, bld.minZ, bld.width, true, SumbalWorldData.WallFacing.SOUTH)
                    buildSegmentedWall(bld.minX, bld.cz, bld.depth, false, SumbalWorldData.WallFacing.WEST)
                    buildSegmentedWall(bld.maxX, bld.cz, bld.depth, false, SumbalWorldData.WallFacing.EAST)
                }

                if (bld.floors == 2) {
                    val f1y = y0 + fh
                    val stairStripW = 2.4f
                    val mainSlabW = (bld.width - stairStripW).coerceAtLeast(3f)
                    b.box(bld.maxX - mainSlabW * 0.5f, f1y + 0.08f, glZ(bld.cz), mainSlabW, 0.18f, bld.depth - 0.3f, 0.48f, 0.46f, 0.43f, 0.85f)
                    // Exterior floor belt trim
                    b.box(bld.cx, f1y + 0.08f, glZ(bld.cz), bld.width + 0.18f, 0.20f, bld.depth + 0.18f, bld.wallR * 0.76f, bld.wallG * 0.76f, bld.wallB * 0.76f, 0.85f)

                    val stairX = bld.minX + 1.8f
                    val steps = 6
                    val stairSpanZ = bld.depth - 2.4f
                    val stepDz = stairSpanZ / steps
                    for (s in 0 until steps) {
                        val sy = y0 + (s + 0.5f) * (fh / steps)
                        val sz = bld.minZ + 1.2f + (s + 0.5f) * stepDz
                        b.box(stairX, sy, glZ(sz), 1.6f, fh / steps, stepDz + 0.12f, 0.56f, 0.46f, 0.36f, 0.85f)
                    }
                    val roofY = y0 + bld.totalWallHeight
                    if (bld.hasRooftopAccess) {
                        b.box(bld.maxX - mainSlabW * 0.5f, roofY + 0.08f, glZ(bld.cz), mainSlabW, 0.16f, bld.depth - 0.4f, bld.roofR, bld.roofG, bld.roofB, 0.78f)
                        for (s in 0 until steps) {
                            val sy = f1y + (s + 0.5f) * (fh / steps)
                            val sz = bld.maxZ - 1.2f - (s + 0.5f) * stepDz
                            b.box(stairX, sy, glZ(sz), 1.6f, fh / steps, stepDz + 0.12f, 0.56f, 0.46f, 0.36f, 0.85f)
                        }
                        b.box(bld.cx, roofY + 0.42f, glZ(bld.maxZ - 0.2f), bld.width, 0.8f, 0.25f, bld.wallR * 0.9f, bld.wallG * 0.9f, bld.wallB * 0.9f, 0.82f)
                        b.box(bld.cx, roofY + 0.42f, glZ(bld.minZ + 0.2f), bld.width, 0.8f, 0.25f, bld.wallR * 0.9f, bld.wallG * 0.9f, bld.wallB * 0.9f, 0.82f)
                    } else {
                        b.box(bld.cx, roofY + 0.08f, glZ(bld.cz), bld.width + 0.9f, 0.16f, bld.depth + 0.9f, bld.roofR * 0.75f, bld.roofG * 0.75f, bld.roofB * 0.75f, 0.45f)
                        b.pyramid(bld.cx, roofY + 0.16f, glZ(bld.cz), bld.width + 0.8f, 1.9f, bld.depth + 0.8f, bld.roofR, bld.roofG, bld.roofB, 0.36f)
                    }
                } else {
                    val roofY = y0 + bld.totalWallHeight
                    b.box(bld.cx, roofY + 0.08f, glZ(bld.cz), bld.width + 0.9f, 0.16f, bld.depth + 0.9f, bld.roofR * 0.75f, bld.roofG * 0.75f, bld.roofB * 0.75f, 0.45f)
                    b.pyramid(bld.cx, roofY + 0.16f, glZ(bld.cz), bld.width + 0.8f, 1.9f, bld.depth + 0.8f, bld.roofR, bld.roofG, bld.roofB, 0.36f)
                }
            } else {
                // Streamlined 4-wall + doorway shell + reflective windows + overhanging roofs for fast 750 batching
                val totalH = bld.totalWallHeight
                val openW = 2.0f
                fun simpleWall(cx: Float, cz: Float, span: Float, horiz: Boolean, facing: SumbalWorldData.WallFacing) {
                    if (bld.doorFacing == facing) {
                        val sideLen = ((span - openW) * 0.5f).coerceAtLeast(0.6f)
                        val lintelH = (totalH - 2.2f).coerceAtLeast(0.5f)
                        if (horiz) {
                            b.box(cx - (openW * 0.5f + sideLen * 0.5f), y0 + totalH * 0.5f, glZ(cz), sideLen, totalH, wallThick, bld.wallR, bld.wallG, bld.wallB, 0.80f)
                            b.box(cx + (openW * 0.5f + sideLen * 0.5f), y0 + totalH * 0.5f, glZ(cz), sideLen, totalH, wallThick, bld.wallR, bld.wallG, bld.wallB, 0.80f)
                            b.box(cx, y0 + 2.2f + lintelH * 0.5f, glZ(cz), openW, lintelH, wallThick, bld.wallR * 0.92f, bld.wallG * 0.92f, bld.wallB * 0.92f, 0.80f)
                        } else {
                            b.box(cx, y0 + totalH * 0.5f, glZ(cz - (openW * 0.5f + sideLen * 0.5f)), wallThick, totalH, sideLen, bld.wallR, bld.wallG, bld.wallB, 0.80f)
                            b.box(cx, y0 + totalH * 0.5f, glZ(cz + (openW * 0.5f + sideLen * 0.5f)), wallThick, totalH, sideLen, bld.wallR, bld.wallG, bld.wallB, 0.80f)
                            b.box(cx, y0 + 2.2f + lintelH * 0.5f, glZ(cz), wallThick, lintelH, openW, bld.wallR * 0.92f, bld.wallG * 0.92f, bld.wallB * 0.92f, 0.80f)
                        }
                    } else {
                        if (horiz) {
                            b.box(cx, y0 + totalH * 0.5f, glZ(cz), span, totalH, wallThick, bld.wallR, bld.wallG, bld.wallB, 0.80f)
                            if (span >= 6f) {
                                b.box(cx - span * 0.24f, y0 + 1.6f, glZ(cz), 1.15f, 1.0f, wallThick + 0.05f, 0.14f, 0.22f, 0.28f, 0.08f)
                                b.box(cx + span * 0.24f, y0 + 1.6f, glZ(cz), 1.15f, 1.0f, wallThick + 0.05f, 0.14f, 0.22f, 0.28f, 0.08f)
                            }
                        } else {
                            b.box(cx, y0 + totalH * 0.5f, glZ(cz), wallThick, totalH, span, bld.wallR, bld.wallG, bld.wallB, 0.80f)
                            if (span >= 6f) {
                                b.box(cx, y0 + 1.6f, glZ(cz - span * 0.24f), wallThick + 0.05f, 1.0f, 1.15f, 0.14f, 0.22f, 0.28f, 0.08f)
                                b.box(cx, y0 + 1.6f, glZ(cz + span * 0.24f), wallThick + 0.05f, 1.0f, 1.15f, 0.14f, 0.22f, 0.28f, 0.08f)
                            }
                        }
                    }
                }
                simpleWall(bld.cx, bld.maxZ, bld.width, true, SumbalWorldData.WallFacing.NORTH)
                simpleWall(bld.cx, bld.minZ, bld.width, true, SumbalWorldData.WallFacing.SOUTH)
                simpleWall(bld.minX, bld.cz, bld.depth, false, SumbalWorldData.WallFacing.WEST)
                simpleWall(bld.maxX, bld.cz, bld.depth, false, SumbalWorldData.WallFacing.EAST)

                val roofY = y0 + totalH
                if (bld.floors == 2) {
                    b.box(bld.cx, y0 + fh + 0.08f, glZ(bld.cz), bld.width - 1.8f, 0.16f, bld.depth - 0.5f, 0.52f, 0.50f, 0.46f, 0.85f)
                    b.box(bld.cx, roofY + 0.08f, glZ(bld.cz), bld.width + 0.8f, 0.18f, bld.depth + 0.8f, bld.roofR * 0.82f, bld.roofG * 0.82f, bld.roofB * 0.82f, 0.45f)
                    b.pyramid(bld.cx, roofY + 0.17f, glZ(bld.cz), bld.width + 0.75f, 1.85f, bld.depth + 0.75f, bld.roofR, bld.roofG, bld.roofB, 0.38f)

                    // Kashmiri timber veranda balcony & wooden railings on G+1 residential houses
                    if (bld.category == SumbalWorldData.BuildingCategory.RESIDENTIAL_HOUSE) {
                        val wr = 0.52f; val wg = 0.32f; val wb = 0.18f
                        when (bld.doorFacing) {
                            SumbalWorldData.WallFacing.NORTH -> {
                                val bz = bld.maxZ + 0.65f
                                b.box(bld.cx, y0 + fh + 0.06f, glZ(bz), bld.width + 0.2f, 0.16f, 1.25f, wr, wg, wb, 0.80f)
                                b.box(bld.cx, y0 + fh + 0.58f, glZ(bz + 0.55f), bld.width + 0.2f, 0.68f, 0.12f, wr * 0.9f, wg * 0.9f, wb * 0.9f, 0.82f)
                            }
                            SumbalWorldData.WallFacing.SOUTH -> {
                                val bz = bld.minZ - 0.65f
                                b.box(bld.cx, y0 + fh + 0.06f, glZ(bz), bld.width + 0.2f, 0.16f, 1.25f, wr, wg, wb, 0.80f)
                                b.box(bld.cx, y0 + fh + 0.58f, glZ(bz - 0.55f), bld.width + 0.2f, 0.68f, 0.12f, wr * 0.9f, wg * 0.9f, wb * 0.9f, 0.82f)
                            }
                            SumbalWorldData.WallFacing.EAST -> {
                                val bx = bld.maxX + 0.65f
                                b.box(bx, y0 + fh + 0.06f, glZ(bld.cz), 1.25f, 0.16f, bld.depth + 0.2f, wr, wg, wb, 0.80f)
                                b.box(bx + 0.55f, y0 + fh + 0.58f, glZ(bld.cz), 0.12f, 0.68f, bld.depth + 0.2f, wr * 0.9f, wg * 0.9f, wb * 0.9f, 0.82f)
                            }
                            SumbalWorldData.WallFacing.WEST -> {
                                val bx = bld.minX - 0.65f
                                b.box(bx, y0 + fh + 0.06f, glZ(bld.cz), 1.25f, 0.16f, bld.depth + 0.2f, wr, wg, wb, 0.80f)
                                b.box(bx - 0.55f, y0 + fh + 0.58f, glZ(bld.cz), 0.12f, 0.68f, bld.depth + 0.2f, wr * 0.9f, wg * 0.9f, wb * 0.9f, 0.82f)
                            }
                        }
                    }
                } else {
                    b.box(bld.cx, roofY + 0.07f, glZ(bld.cz), bld.width + 0.8f, 0.14f, bld.depth + 0.8f, bld.roofR * 0.78f, bld.roofG * 0.78f, bld.roofB * 0.78f, 0.45f)
                    b.pyramid(bld.cx, roofY + 0.14f, glZ(bld.cz), bld.width + 0.7f, 1.75f, bld.depth + 0.7f, bld.roofR, bld.roofG, bld.roofB, 0.38f)
                }
            }

            if (bld.hasDome) {
                val roofY = y0 + bld.totalWallHeight
                b.dome(bld.cx, roofY + 0.15f, glZ(bld.cz), 3.9f, 4.2f, 12, 5, 0.12f, 0.54f, 0.46f, 0.22f)
                b.cylinder(bld.maxX - 1.5f, roofY, glZ(bld.minZ + 1.5f), 0.78f, 0.68f, 7.6f, 10, 0.90f, 0.88f, 0.84f, 0.65f)
                b.dome(bld.maxX - 1.5f, roofY + 7.6f, glZ(bld.minZ + 1.5f), 0.95f, 1.8f, 10, 4, 0.88f, 0.70f, 0.22f, 0.18f)
            }
        }

        // Sumbal Filling Station fuel canopy (-295, 765) & South Gate arch (520, -810)
        val fsY = SumbalWorldData.getRawTerrainHeight(-295f, 765f)
        b.box(-295f, fsY + 4.4f, glZ(765f), 16f, 0.7f, 10f, 0.86f, 0.36f, 0.14f, 0.35f)
        b.cylinder(-301f, fsY, glZ(761f), 0.28f, 0.28f, 4.4f, 8, 0.82f, 0.82f, 0.82f, 0.35f)
        b.cylinder(-289f, fsY, glZ(761f), 0.28f, 0.28f, 4.4f, 8, 0.82f, 0.82f, 0.82f, 0.35f)
        b.cylinder(-301f, fsY, glZ(769f), 0.28f, 0.28f, 4.4f, 8, 0.82f, 0.82f, 0.82f, 0.35f)
        b.cylinder(-289f, fsY, glZ(769f), 0.28f, 0.28f, 4.4f, 8, 0.82f, 0.82f, 0.82f, 0.35f)

        val sgY = SumbalWorldData.getRawTerrainHeight(520f, -810f)
        b.box(520f, sgY + 6.8f, glZ(-810f), 22f, 1.6f, 3.2f, 0.62f, 0.58f, 0.54f, 0.78f)
        b.cylinder(510f, sgY, glZ(-810f), 0.9f, 0.8f, 6.8f, 8, 0.58f, 0.54f, 0.50f, 0.82f)
        b.cylinder(530f, sgY, glZ(-810f), 0.9f, 0.8f, 6.8f, 8, 0.58f, 0.54f, 0.50f, 0.82f)

        return b.toArray()
    }

    fun buildTreesMesh(quality: GraphicsQuality): FloatArray {
        val b = FloatBufferBuilder(90000)
        val allTrees = SumbalWorldData.trees
        val count = (allTrees.size * quality.treeDensityFactor).toInt().coerceAtLeast(60)
        for (i in 0 until min(count, allTrees.size)) {
            val t = allTrees[i]
            val ty = SumbalWorldData.getRawTerrainHeight(t.x, t.z)
            val trunkH = t.height * 0.45f
            b.cylinder(t.x, ty, glZ(t.z), 0.32f, 0.20f, trunkH, 7, 0.32f, 0.22f, 0.14f, 0.92f)

            val (cr, cg, cb) = when (t.species) {
                SumbalWorldData.TreeSpecies.CHINAR -> Triple(0.74f, 0.42f, 0.15f)
                SumbalWorldData.TreeSpecies.POPLAR -> Triple(0.22f, 0.48f, 0.17f)
                SumbalWorldData.TreeSpecies.WILLOW -> Triple(0.26f, 0.50f, 0.22f)
                SumbalWorldData.TreeSpecies.APPLE_ORCHARD -> Triple(0.24f, 0.46f, 0.18f)
                SumbalWorldData.TreeSpecies.KASHMIR_PINE -> Triple(0.11f, 0.30f, 0.16f)
            }
            val canopyH = t.height * 0.65f
            val r = t.canopyRadius
            if (t.species == SumbalWorldData.TreeSpecies.KASHMIR_PINE || t.species == SumbalWorldData.TreeSpecies.POPLAR) {
                b.cylinder(t.x, ty + trunkH * 0.65f, glZ(t.z), r, r * 0.1f, canopyH * 0.58f, 7, cr, cg, cb, 0.90f, capTop = false)
                b.cylinder(t.x, ty + trunkH * 0.65f + canopyH * 0.38f, glZ(t.z), r * 0.72f, 0.05f, canopyH * 0.52f, 7, cr * 1.08f, cg * 1.08f, cb * 1.08f, 0.90f, capTop = false)
            } else {
                b.dome(t.x, ty + trunkH * 0.85f, glZ(t.z), r * 0.95f, canopyH * 0.65f, 8, 3, cr, cg, cb, 0.90f)
                b.dome(t.x + r * 0.22f, ty + trunkH * 0.95f, glZ(t.z - r * 0.18f), r * 0.68f, canopyH * 0.52f, 7, 3, cr * 1.06f, cg * 1.06f, cb * 1.04f, 0.90f)
            }
        }
        return b.toArray()
    }

    fun buildUnitCubeMesh(): FloatArray {
        val b = FloatBufferBuilder(360)
        b.box(0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f, 1f, 0.55f)
        return b.toArray()
    }

    fun buildUnitCylinderMesh(): FloatArray {
        val b = FloatBufferBuilder(1600)
        b.cylinder(0f, -0.5f, 0f, 0.5f, 0.5f, 1.0f, 12, 1f, 1f, 1f, 0.52f)
        return b.toArray()
    }

    fun buildUnitSphereMesh(): FloatArray {
        val b = FloatBufferBuilder(4800)
        b.sphere(0f, 0f, 0f, 0.5f, segments = 12, rings = 8, r = 1f, g = 1f, b = 1f, rough = 0.50f)
        return b.toArray()
    }

    fun buildShadowDiscMesh(): FloatArray {
        val b = FloatBufferBuilder(600)
        val segs = 14
        val step = (2f * PI.toFloat()) / segs
        for (i in 0 until segs) {
            val a0 = i * step
            val a1 = (i + 1) * step
            b.vertex(0f, 0f, 0f, 0f, 1f, 0f, 0.05f, 0.06f, 0.08f, 0.98f)
            b.vertex(cos(a1) * 0.5f, 0f, sin(a1) * 0.5f, 0f, 1f, 0f, 0.05f, 0.06f, 0.08f, 0.98f)
            b.vertex(cos(a0) * 0.5f, 0f, sin(a0) * 0.5f, 0f, 1f, 0f, 0.05f, 0.06f, 0.08f, 0.98f)
        }
        return b.toArray()
    }

    /**
     * Multi-part realistic rifle / sniper / handgun unit meshes oriented along +Z (or -Z in GL forward)
     */
    fun buildRifleMesh(): FloatArray {
        val b = FloatBufferBuilder(2400)
        // Receiver body
        b.box(0f, 0.02f, 0f, 0.07f, 0.11f, 0.44f, 0.88f, 0.88f, 0.90f, 0.34f)
        // Tactical stock
        b.box(0f, 0f, 0.32f, 0.055f, 0.10f, 0.24f, 0.22f, 0.22f, 0.24f, 0.72f)
        // Barrel + suppressor/flash hider extending forward (-Z in GL)
        b.box(0f, 0.04f, -0.38f, 0.032f, 0.032f, 0.36f, 0.28f, 0.30f, 0.34f, 0.22f)
        // Curved magazine
        b.box(0f, -0.10f, -0.06f, 0.042f, 0.16f, 0.075f, 0.35f, 0.34f, 0.32f, 0.45f)
        // Pistol grip
        b.box(0f, -0.08f, 0.14f, 0.045f, 0.12f, 0.055f, 0.18f, 0.18f, 0.20f, 0.75f)
        // Optic sight rail
        b.box(0f, 0.10f, -0.02f, 0.045f, 0.048f, 0.14f, 0.15f, 0.16f, 0.18f, 0.25f)
        return b.toArray()
    }

    fun buildSniperMesh(): FloatArray {
        val b = FloatBufferBuilder(2400)
        b.box(0f, 0.02f, 0.05f, 0.075f, 0.10f, 0.54f, 0.85f, 0.85f, 0.88f, 0.36f)
        b.box(0f, 0f, 0.42f, 0.06f, 0.11f, 0.26f, 0.24f, 0.25f, 0.22f, 0.68f)
        b.box(0f, 0.04f, -0.48f, 0.028f, 0.028f, 0.56f, 0.25f, 0.28f, 0.30f, 0.20f)
        // 8x scope tube + lens
        b.box(0f, 0.11f, -0.04f, 0.052f, 0.052f, 0.28f, 0.16f, 0.17f, 0.18f, 0.18f)
        b.box(0f, 0.11f, -0.185f, 0.044f, 0.044f, 0.02f, 0.12f, 0.45f, 0.72f, 0.05f)
        return b.toArray()
    }

    fun buildSkyDomeMesh(): FloatArray {
        val b = FloatBufferBuilder(5000)
        val segs = 24
        val rings = 8
        val azStep = (2f * PI.toFloat()) / segs
        val polStep = (0.52f * PI.toFloat()) / rings
        for (ring in 0 until rings) {
            val p0 = -0.05f + ring * polStep
            val p1 = -0.05f + (ring + 1) * polStep
            val y0 = sin(p0); val r0 = cos(p0)
            val y1 = sin(p1); val r1 = cos(p1)
            for (seg in 0 until segs) {
                val a0 = seg * azStep
                val a1 = (seg + 1) * azStep
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                // Inside-facing winding
                b.vertex(c0 * r0, y0, s0 * r0, 0f, 1f, 0f, 1f, 1f, 1f, 1f)
                b.vertex(c1 * r1, y1, s1 * r1, 0f, 1f, 0f, 1f, 1f, 1f, 1f)
                b.vertex(c1 * r0, y0, s1 * r0, 0f, 1f, 0f, 1f, 1f, 1f, 1f)

                b.vertex(c0 * r0, y0, s0 * r0, 0f, 1f, 0f, 1f, 1f, 1f, 1f)
                b.vertex(c0 * r1, y1, s0 * r1, 0f, 1f, 0f, 1f, 1f, 1f, 1f)
                b.vertex(c1 * r1, y1, s1 * r1, 0f, 1f, 0f, 1f, 1f, 1f, 1f)
            }
        }
        return b.toArray()
    }

    fun buildZoneCylinderMesh(): FloatArray {
        val b = FloatBufferBuilder(4800)
        val segs = 64
        val height = 140f
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
            val x0 = cos(a0); val z0 = glZ(sin(a0))
            val x1 = cos(a1); val z1 = glZ(sin(a1))
            b.quad(
                x0, -10f, z0,
                x1, -10f, z1,
                x1, height, z1,
                x0, height, z0,
                0.15f, 0.55f, 1.0f, 0.2f
            )
        }
        return b.toArray()
    }
}
