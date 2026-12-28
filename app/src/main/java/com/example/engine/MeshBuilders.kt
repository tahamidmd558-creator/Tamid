package com.example.engine

import android.graphics.Color
import com.example.model.CarBodyStyle
import com.example.model.CarSpec
import com.example.model.TrackBiome
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class GlMesh(
    val vertexBuffer: FloatBuffer,
    val vertexCount: Int,
    val strideFloats: Int // e.g. 10: pos(3)+norm(3)+col(3)+extra(1)
)

object MeshBuilders {

    private fun toFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(data); position(0) }

    // -------------------------------------------------------------------------
    // 1. SKY DOME (Unit cube surrounding camera)
    // -------------------------------------------------------------------------
    fun buildSkyCube(): FloatBuffer {
        val v = floatArrayOf(
            -1f, -1f, -1f,  1f, -1f, -1f,  1f,  1f, -1f,
            -1f, -1f, -1f,  1f,  1f, -1f, -1f,  1f, -1f,
            -1f, -1f,  1f,  1f,  1f,  1f,  1f, -1f,  1f,
            -1f, -1f,  1f, -1f,  1f,  1f,  1f,  1f,  1f,
            -1f,  1f, -1f,  1f,  1f, -1f,  1f,  1f,  1f,
            -1f,  1f, -1f,  1f,  1f,  1f, -1f,  1f,  1f,
            -1f, -1f, -1f,  1f, -1f,  1f,  1f, -1f, -1f,
            -1f, -1f, -1f, -1f, -1f,  1f,  1f, -1f,  1f,
            -1f, -1f, -1f, -1f,  1f,  1f, -1f, -1f,  1f,
            -1f, -1f, -1f, -1f,  1f, -1f, -1f,  1f,  1f,
             1f, -1f, -1f,  1f, -1f,  1f,  1f,  1f,  1f,
             1f, -1f, -1f,  1f,  1f,  1f,  1f,  1f, -1f
        )
        return toFloatBuffer(v)
    }

    // -------------------------------------------------------------------------
    // 2. PROCEDURAL HYDRAULIC EROSION TERRAIN MESH
    // -------------------------------------------------------------------------
    fun buildErodedTerrain(spline: TrackSpline): GlMesh {
        val grid = 72
        val halfSpan = 390f
        val cell = (halfSpan * 2f) / grid
        val heights = FloatArray((grid + 1) * (grid + 1))
        val seed = spline.spec.seed
        val ridgeH = spline.spec.ridgeHeight

        // Initial multi-octave fBM heightfield
        for (gz in 0..grid) {
            for (gx in 0..grid) {
                val wx = -halfSpan + gx * cell
                val wz = -halfSpan + gz * cell
                val base = fbm2d(wx * 0.0085f, wz * 0.0085f, seed)
                val ridged = 1f - abs(fbm2d(wx * 0.016f, wz * 0.016f, seed + 17) * 2f - 1f)
                heights[gz * (grid + 1) + gx] = (base * 0.55f + ridged * ridged * 0.72f) * ridgeH
            }
        }

        // Hydraulic erosion simulation (droplet-based carving of gullies & ridges)
        val droplets = (1400 * spline.spec.erosionStrength).toInt().coerceIn(500, 1800)
        val rng = Random(seed + 99)
        for (d in 0 until droplets) {
            var px = rng.nextFloat() * (grid - 2) + 1f
            var pz = rng.nextFloat() * (grid - 2) + 1f
            var vx = 0f
            var vz = 0f
            var water = 1f
            var sediment = 0f
            val inertia = 0.25f
            val capacity = 3.2f * spline.spec.erosionStrength
            val erodeRate = 0.28f
            val depositRate = 0.22f
            val evapRate = 0.04f

            for (step in 0 until 24) {
                val ix = px.toInt().coerceIn(1, grid - 2)
                val iz = pz.toInt().coerceIn(1, grid - 2)
                val idx = iz * (grid + 1) + ix
                val hL = heights[idx - 1]
                val hR = heights[idx + 1]
                val hD = heights[idx - (grid + 1)]
                val hU = heights[idx + (grid + 1)]
                val gx = (hR - hL) * 0.5f
                val gz = (hU - hD) * 0.5f

                vx = vx * inertia - gx * (1f - inertia)
                vz = vz * inertia - gz * (1f - inertia)
                val len = sqrt(vx * vx + vz * vz)
                if (len < 0.001f) break
                vx /= len; vz /= len

                val nx = px + vx
                val nz = pz + vz
                if (nx < 1f || nx > grid - 2f || nz < 1f || nz > grid - 2f) break

                val oldH = heights[idx]
                val newH = heights[nz.toInt() * (grid + 1) + nx.toInt()]
                val deltaH = newH - oldH
                val cap = max(-deltaH, 0.08f) * water * capacity

                if (sediment > cap || deltaH > 0f) {
                    val amount = if (deltaH > 0f) min(deltaH, sediment) else (sediment - cap) * depositRate
                    sediment -= amount
                    heights[idx] += amount
                } else {
                    val amount = min((cap - sediment) * erodeRate, -deltaH + 0.05f)
                    sediment += amount
                    heights[idx] -= amount
                    // Soften neighbors for natural gullies
                    heights[idx - 1] -= amount * 0.14f
                    heights[idx + 1] -= amount * 0.14f
                    heights[idx - (grid + 1)] -= amount * 0.14f
                    heights[idx + (grid + 1)] -= amount * 0.14f
                }

                px = nx; pz = nz
                water *= (1f - evapRate)
            }
        }

        // Flatten & carve road corridor cleanly so terrain never clips asphalt
        val clearInner = spline.spec.roadWidth * 0.85f
        val clearOuter = spline.spec.roadWidth * 2.75f
        for (gz in 0..grid) {
            for (gx in 0..grid) {
                val wx = -halfSpan + gx * cell
                val wz = -halfSpan + gz * cell
                val (roadDist, roadY) = spline.nearestRoadDistance(wx, wz)
                val idx = gz * (grid + 1) + gx
                val curH = heights[idx]
                if (roadDist < clearInner) {
                    heights[idx] = roadY - 1.15f
                } else if (roadDist < clearOuter) {
                    val t = smoothstep(clearInner, clearOuter, roadDist)
                    heights[idx] = (roadY - 1.15f) * (1f - t) + (curH + roadY * 0.35f) * t
                } else {
                    // Add dramatic distant peaks/canyon walls
                    val wallBoost = smoothstep(clearOuter, clearOuter + 85f, roadDist)
                    heights[idx] = curH + wallBoost * ridgeH * 0.48f - 2.0f
                }
            }
        }

        // Compute smooth vertex normals
        val normals = Array(heights.size) { FloatArray(3) }
        for (gz in 0..grid) {
            for (gx in 0..grid) {
                val xm = (gx - 1).coerceAtLeast(0)
                val xp = (gx + 1).coerceAtMost(grid)
                val zm = (gz - 1).coerceAtLeast(0)
                val zp = (gz + 1).coerceAtMost(grid)
                val hL = heights[gz * (grid + 1) + xm]
                val hR = heights[gz * (grid + 1) + xp]
                val hD = heights[zm * (grid + 1) + gx]
                val hU = heights[zp * (grid + 1) + gx]
                var nx = hL - hR
                var ny = 2f * cell
                var nz = hD - hU
                val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.001f)
                nx /= l; ny /= l; nz /= l
                val idx = gz * (grid + 1) + gx
                normals[idx][0] = nx
                normals[idx][1] = ny
                normals[idx][2] = nz
            }
        }

        // Build triangle list (10 floats per vertex)
        val stride = 10
        val out = FloatArray(grid * grid * 6 * stride)
        var ptr = 0
        for (gz in 0 until grid) {
            for (gx in 0 until grid) {
                val i00 = gz * (grid + 1) + gx
                val i10 = i00 + 1
                val i01 = i00 + (grid + 1)
                val i11 = i01 + 1

                val corners = intArrayOf(i00, i01, i10, i10, i01, i11)
                for (ci in corners) {
                    val cz = ci / (grid + 1)
                    val cx = ci % (grid + 1)
                    val wx = -halfSpan + cx * cell
                    val wy = heights[ci]
                    val wz = -halfSpan + cz * cell
                    val n = normals[ci]
                    val slope = 1f - n[1]
                    val col = terrainColor(spline.spec.biome, wy, slope, ridgeH, wx, wz)
                    out[ptr++] = wx; out[ptr++] = wy; out[ptr++] = wz
                    out[ptr++] = n[0]; out[ptr++] = n[1]; out[ptr++] = n[2]
                    out[ptr++] = col[0]; out[ptr++] = col[1]; out[ptr++] = col[2]
                    out[ptr++] = 0.88f // matte roughness
                }
            }
        }
        return GlMesh(toFloatBuffer(out), grid * grid * 6, stride)
    }

    private fun terrainColor(biome: TrackBiome, y: Float, slope: Float, ridgeH: Float, x: Float, z: Float): FloatArray {
        val hN = ((y + 6f) / (ridgeH * 1.45f)).coerceIn(0f, 1f)
        // Sedimentary erosion strata bands
        val strata = 0.5f + 0.5f * sin(y * 0.85f + sin(x * 0.04f) * 0.8f)
        return when (biome) {
            TrackBiome.RED_CANYON -> {
                val baseR = 0.56f + hN * 0.22f + strata * 0.10f - slope * 0.12f
                val baseG = 0.24f + hN * 0.14f + strata * 0.06f - slope * 0.08f
                val baseB = 0.14f + hN * 0.09f + strata * 0.02f
                floatArrayOf(baseR.coerceIn(0f, 1f), baseG.coerceIn(0f, 1f), baseB.coerceIn(0f, 1f))
            }
            TrackBiome.ALPINE_SNOW -> {
                val snow = smoothstep(0.32f, 0.58f, hN - slope * 0.45f)
                val rock = floatArrayOf(0.24f + strata * 0.06f, 0.28f + strata * 0.06f, 0.36f + strata * 0.07f)
                val white = floatArrayOf(0.84f, 0.90f, 0.97f)
                floatArrayOf(
                    rock[0] * (1f - snow) + white[0] * snow,
                    rock[1] * (1f - snow) + white[1] * snow,
                    rock[2] * (1f - snow) + white[2] * snow
                )
            }
            TrackBiome.NEON_HARBOR -> {
                val glow = if (abs(sin(x * 0.06f) * cos(z * 0.06f)) > 0.92f) 0.16f else 0f
                floatArrayOf(0.06f + glow * 0.1f, 0.10f + hN * 0.06f + glow * 0.8f, 0.18f + hN * 0.12f + glow)
            }
            TrackBiome.COASTAL_CLIFF -> {
                val grass = smoothstep(0.45f, 0.15f, slope)
                floatArrayOf(
                    0.34f * (1f - grass) + 0.19f * grass,
                    0.29f * (1f - grass) + 0.42f * grass,
                    0.22f * (1f - grass) + 0.18f * grass
                )
            }
            TrackBiome.VOLCANIC_RIDGE -> {
                val ember = smoothstep(0.75f, 0.95f, slope) * (1f - hN) * 0.45f
                floatArrayOf(0.11f + strata * 0.05f + ember, 0.10f + strata * 0.03f + ember * 0.25f, 0.12f + hN * 0.06f)
            }
            TrackBiome.EMERALD_VALLEY -> {
                val moss = smoothstep(0.55f, 0.12f, slope)
                floatArrayOf(
                    0.22f * (1f - moss) + 0.14f * moss,
                    0.23f * (1f - moss) + 0.39f * moss,
                    0.20f * (1f - moss) + 0.22f * moss
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3. ROAD MESH + RUMBLE CURBS + GUARDRAILS + START GANTRY + SCENERY PYLONS
    // -------------------------------------------------------------------------
    fun buildTrackMesh(spline: TrackSpline): GlMesh {
        val list = ArrayList<Float>(spline.samples.size * 120)
        val halfW = spline.spec.roadWidth * 0.5f
        val curbW = 1.05f
        val railH = 1.15f
        val n = spline.samples.size
        val neon = spline.spec.biome == TrackBiome.NEON_HARBOR
        val snowy = spline.spec.biome == TrackBiome.ALPINE_SNOW

        fun pushVert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, r: Float, g: Float, b: Float, rough: Float) {
            list.add(x); list.add(y); list.add(z)
            list.add(nx); list.add(ny); list.add(nz)
            list.add(r); list.add(g); list.add(b)
            list.add(rough)
        }

        fun pushQuad(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float,
            dx: Float, dy: Float, dz: Float,
            nx: Float, ny: Float, nz: Float,
            r: Float, g: Float, b: Float, rough: Float
        ) {
            pushVert(ax, ay, az, nx, ny, nz, r, g, b, rough)
            pushVert(bx, by, bz, nx, ny, nz, r, g, b, rough)
            pushVert(cx, cy, cz, nx, ny, nz, r, g, b, rough)
            pushVert(ax, ay, az, nx, ny, nz, r, g, b, rough)
            pushVert(cx, cy, cz, nx, ny, nz, r, g, b, rough)
            pushVert(dx, dy, dz, nx, ny, nz, r, g, b, rough)
        }

        for (i in 0 until n) {
            val a = spline.samples[i]
            val b = spline.samples[(i + 1) % n]
            val shade = if ((i / 2) % 2 == 0) 0.14f else 0.175f
            val asphaltR = if (snowy) shade + 0.08f else shade
            val asphaltG = if (snowy) shade + 0.11f else shade + 0.01f
            val asphaltB = if (snowy) shade + 0.18f else shade + 0.03f
            val rough = if (neon) 0.18f else 0.42f

            // Main asphalt deck
            pushQuad(
                a.x - a.rx * halfW, a.y, a.z - a.rz * halfW,
                b.x - b.rx * halfW, b.y, b.z - b.rz * halfW,
                b.x + b.rx * halfW, b.y, b.z + b.rz * halfW,
                a.x + a.rx * halfW, a.y, a.z + a.rz * halfW,
                a.nx, a.ny, a.nz,
                asphaltR, asphaltG, asphaltB, rough
            )

            // Center dashed racing line
            if (i % 4 < 2) {
                val lw = 0.22f
                val lr = if (neon) 0.0f else 0.94f
                val lg = if (neon) 0.92f else 0.88f
                val lb = if (neon) 1.0f else 0.72f
                pushQuad(
                    a.x - a.rx * lw + a.nx * 0.04f, a.y + 0.04f, a.z - a.rz * lw + a.nz * 0.04f,
                    b.x - b.rx * lw + b.nx * 0.04f, b.y + 0.04f, b.z - b.rz * lw + b.nz * 0.04f,
                    b.x + b.rx * lw + b.nx * 0.04f, b.y + 0.04f, b.z + b.rz * lw + b.nz * 0.04f,
                    a.x + a.rx * lw + a.nx * 0.04f, a.y + 0.04f, a.z + a.rz * lw + a.nz * 0.04f,
                    a.nx, a.ny, a.nz,
                    lr, lg, lb, 0.2f
                )
            }

            // Start / Finish checkered strip
            if (i == 0 || i == 1) {
                for (sq in 0 until 8) {
                    val u0 = -halfW + (sq / 8f) * halfW * 2f
                    val u1 = -halfW + ((sq + 1) / 8f) * halfW * 2f
                    val white = (sq + i) % 2 == 0
                    val c = if (white) 0.95f else 0.06f
                    pushQuad(
                        a.x + a.rx * u0, a.y + 0.06f, a.z + a.rz * u0,
                        b.x + b.rx * u0, b.y + 0.06f, b.z + b.rz * u0,
                        b.x + b.rx * u1, b.y + 0.06f, b.z + b.rz * u1,
                        a.x + a.rx * u1, a.y + 0.06f, a.z + a.rz * u1,
                        a.nx, a.ny, a.nz, c, c, c, 0.35f
                    )
                }
            }

            // Apex red/white (or cyan/magenta neon) rumble curbs
            val curbRed = (i % 2 == 0)
            val cr = if (neon) (if (curbRed) 0.0f else 0.92f) else (if (curbRed) 0.92f else 0.95f)
            val cg = if (neon) (if (curbRed) 0.90f else 0.16f) else (if (curbRed) 0.16f else 0.95f)
            val cb = if (neon) (if (curbRed) 1.0f else 0.56f) else (if (curbRed) 0.22f else 0.96f)

            for (side in floatArrayOf(-1f, 1f)) {
                val inner = halfW * side
                val outer = (halfW + curbW) * side
                pushQuad(
                    a.x + a.rx * inner, a.y + 0.03f, a.z + a.rz * inner,
                    b.x + b.rx * inner, b.y + 0.03f, b.z + b.rz * inner,
                    b.x + b.rx * outer, b.y + 0.10f, b.z + b.rz * outer,
                    a.x + a.rx * outer, a.y + 0.10f, a.z + a.rz * outer,
                    a.nx, a.ny, a.nz, cr, cg, cb, 0.45f
                )

                // Guardrails
                val railX = (halfW + curbW + 0.25f) * side
                val gxA = a.x + a.rx * railX; val gyA = a.y; val gzA = a.z + a.rz * railX
                val gxB = b.x + b.rx * railX; val gyB = b.y; val gzB = b.z + b.rz * railX
                val gr = if (neon && i % 6 == 0) 0.0f else 0.56f
                val gg = if (neon && i % 6 == 0) 0.90f else 0.62f
                val gb = if (neon && i % 6 == 0) 1.0f else 0.70f
                pushQuad(
                    gxA, gyA + 0.12f, gzA,
                    gxB, gyB + 0.12f, gzB,
                    gxB, gyB + railH, gzB,
                    gxA, gyA + railH, gzA,
                    -a.rx * side, 0.15f, -a.rz * side, gr, gg, gb, 0.30f
                )

                // Roadside glowing beacons / light posts on curves and every 10 segments
                if (i % 10 == 0 || (abs(a.curvature) > 0.12f && i % 5 == 0)) {
                    val px = a.x + a.rx * (halfW + curbW + 1.0f) * side
                    val pz = a.z + a.rz * (halfW + curbW + 1.0f) * side
                    val postH = if (neon) 6.5f else 4.2f
                    addBox(list, px, a.y + postH * 0.5f, pz, 0.35f, postH, 0.35f, 0.22f, 0.26f, 0.34f, 0.4f)
                    val br = if (abs(a.curvature) > 0.12f) 1.0f else if (neon) 0.0f else 1.0f
                    val bg = if (abs(a.curvature) > 0.12f) 0.62f else if (neon) 0.9f else 0.85f
                    val bb = if (abs(a.curvature) > 0.12f) 0.04f else 1.0f
                    addBox(list, px, a.y + postH + 0.2f, pz, 0.85f, 0.55f, 0.85f, br, bg, bb, 0.05f)
                }
            }

            // Start / Finish overhead light gantry
            if (i == 0) {
                val pL = halfW + curbW + 1.2f
                addBox(list, a.x - a.rx * pL, a.y + 4.5f, a.z - a.rz * pL, 0.9f, 9f, 0.9f, 0.18f, 0.22f, 0.30f, 0.3f)
                addBox(list, a.x + a.rx * pL, a.y + 4.5f, a.z + a.rz * pL, 0.9f, 9f, 0.9f, 0.18f, 0.22f, 0.30f, 0.3f)
                addBox(list, a.x, a.y + 8.8f, a.z, (pL * 2f) + 1.2f, 1.35f, 1.2f, 0.0f, 0.90f, 1.0f, 0.08f)
            }

            // Simple stylized roadside pines / boulders / monoliths
            if (i % 7 == 0) {
                val side = if (i % 14 == 0) 1f else -1f
                val dist = halfW + 9f + (i % 5) * 4f
                val tx = a.x + a.rx * dist * side
                val tz = a.z + a.rz * dist * side
                when (spline.spec.biome) {
                    TrackBiome.ALPINE_SNOW, TrackBiome.EMERALD_VALLEY, TrackBiome.COASTAL_CLIFF -> {
                        val tr = if (spline.spec.biome == TrackBiome.ALPINE_SNOW) 0.16f else 0.12f
                        val tg = if (spline.spec.biome == TrackBiome.ALPINE_SNOW) 0.36f else 0.44f
                        val tb = if (spline.spec.biome == TrackBiome.ALPINE_SNOW) 0.34f else 0.18f
                        addBox(list, tx, a.y + 1.2f, tz, 0.8f, 2.8f, 0.8f, 0.34f, 0.22f, 0.14f, 0.9f)
                        addBox(list, tx, a.y + 4.2f, tz, 3.6f, 4.0f, 3.6f, tr, tg, tb, 0.85f)
                        addBox(list, tx, a.y + 7.2f, tz, 2.2f, 3.2f, 2.2f, tr + 0.06f, tg + 0.08f, tb + 0.06f, 0.85f)
                    }
                    TrackBiome.NEON_HARBOR -> {
                        val bh = 14f + (i % 4) * 9f
                        val tint = if ((i / 7) % 2 == 0) 0.0f else 0.85f
                        addBox(list, tx, a.y + bh * 0.5f, tz, 6.5f, bh, 6.5f, 0.07f, 0.10f, 0.18f, 0.25f)
                        addBox(list, tx, a.y + bh - 1.2f, tz, 6.8f, 0.9f, 6.8f, tint, 0.88f, 1.0f, 0.05f)
                    }
                    else -> {
                        // Eroded rock pillar / canyon boulder
                        val h = 4f + (i % 3) * 2.5f
                        val rr = if (spline.spec.biome == TrackBiome.RED_CANYON) 0.58f else 0.18f
                        val rg = if (spline.spec.biome == TrackBiome.RED_CANYON) 0.28f else 0.16f
                        val rb = if (spline.spec.biome == TrackBiome.RED_CANYON) 0.16f else 0.19f
                        addBox(list, tx, a.y + h * 0.45f, tz, 4.2f, h, 3.8f, rr, rg, rb, 0.92f)
                    }
                }
            }
        }

        val arr = FloatArray(list.size) { list[it] }
        return GlMesh(toFloatBuffer(arr), list.size / 10, 10)
    }

    // -------------------------------------------------------------------------
    // 4. SCULPTED 3D RACING CAR MESH (multi-part chassis, cabin, wing, wheels, LEDs)
    // -------------------------------------------------------------------------
    fun buildCarMesh(spec: CarSpec, paintHex: String, accentHex: String): GlMesh {
        val list = ArrayList<Float>(1600)
        val p = parseHex(paintHex)
        val a = parseHex(accentHex)
        val ws = spec.widthScale
        val ls = spec.lengthScale
        val hs = spec.heightScale

        // Emissive flag: 0.0 = metallic body, 0.55 = brake/taillight, 0.92 = headlight/LED
        // Lower chassis tub / floor
        addBox(list, 0f, 0.34f * hs, 0f, 1.98f * ws, 0.32f * hs, 4.45f * ls, 0.10f, 0.12f, 0.16f, 0.0f)
        // Front aerodynamic splitter (accent)
        addBox(list, 0f, 0.20f * hs, 2.28f * ls, 2.08f * ws, 0.12f * hs, 0.42f * ls, a[0], a[1], a[2], 0.0f)
        // Sculpted main body hull
        addBox(list, 0f, 0.62f * hs, 0f, 2.02f * ws, 0.42f * hs, 4.30f * ls, p[0], p[1], p[2], 0.0f)
        // Hood slope forward
        addBox(list, 0f, 0.68f * hs, 1.38f * ls, 1.66f * ws, 0.26f * hs, 1.48f * ls, p[0] * 0.96f, p[1] * 0.96f, p[2] * 0.96f, 0.0f)
        // Racing center stripe (accent)
        addBox(list, 0f, 0.83f * hs, 1.15f * ls, 0.34f * ws, 0.06f * hs, 1.75f * ls, a[0], a[1], a[2], 0.0f)

        // Side aerodynamic skirts
        addBox(list, -1.04f * ws, 0.38f * hs, 0f, 0.16f * ws, 0.20f * hs, 2.9f * ls, a[0], a[1], a[2], 0.0f)
        addBox(list, 1.04f * ws, 0.38f * hs, 0f, 0.16f * ws, 0.20f * hs, 2.9f * ls, a[0], a[1], a[2], 0.0f)

        // Cabin greenhouse / tinted cockpit glass
        val cabinLen = if (spec.style == CarBodyStyle.MUSCLE) 1.75f else 1.55f
        val cabinZ = if (spec.style == CarBodyStyle.PROTOTYPE) 0.12f else -0.18f
        addBox(list, 0f, 1.06f * hs, cabinZ * ls, 1.42f * ws, 0.46f * hs, cabinLen * ls, 0.06f, 0.11f, 0.19f, 0.0f)
        // Roof cap
        addBox(list, 0f, 1.30f * hs, (cabinZ - 0.10f) * ls, 1.24f * ws, 0.10f * hs, (cabinLen * 0.72f) * ls, p[0], p[1], p[2], 0.0f)

        // Rear diffuser
        addBox(list, 0f, 0.28f * hs, -2.20f * ls, 1.88f * ws, 0.22f * hs, 0.34f * ls, 0.08f, 0.09f, 0.12f, 0.0f)

        // GT Rear Wing / Spoiler
        val wy = (0.95f + spec.wingHeight) * hs
        addBox(list, -0.58f * ws, wy - 0.22f, -1.96f * ls, 0.10f, 0.46f, 0.26f, 0.12f, 0.14f, 0.18f, 0.0f)
        addBox(list, 0.58f * ws, wy - 0.22f, -1.96f * ls, 0.10f, 0.46f, 0.26f, 0.12f, 0.14f, 0.18f, 0.0f)
        addBox(list, 0f, wy, -2.0f * ls, 2.04f * ws, 0.10f, 0.46f, a[0], a[1], a[2], 0.0f)
        // Wing endplates
        addBox(list, -1.03f * ws, wy + 0.02f, -2.0f * ls, 0.08f, 0.32f, 0.54f, p[0], p[1], p[2], 0.0f)
        addBox(list, 1.03f * ws, wy + 0.02f, -2.0f * ls, 0.08f, 0.32f, 0.54f, p[0], p[1], p[2], 0.0f)

        // 4 Wide Performance Wheels + Accent Rim Faces
        val wheelPositions = arrayOf(
            floatArrayOf(-0.98f * ws, 0.34f, 1.38f * ls),
            floatArrayOf(0.98f * ws, 0.34f, 1.38f * ls),
            floatArrayOf(-1.00f * ws, 0.36f, -1.36f * ls),
            floatArrayOf(1.00f * ws, 0.36f, -1.36f * ls)
        )
        for (wp in wheelPositions) {
            addBox(list, wp[0], wp[1], wp[2], 0.38f, 0.68f, 0.68f, 0.08f, 0.09f, 0.10f, 0.0f)
            val rimOffset = if (wp[0] < 0) -0.20f else 0.20f
            addBox(list, wp[0] + rimOffset, wp[1], wp[2], 0.04f, 0.42f, 0.42f, a[0], a[1], a[2], 0.0f)
        }

        // LED Headlights (emissive 0.92)
        addBox(list, -0.68f * ws, 0.58f * hs, 2.18f * ls, 0.44f * ws, 0.14f, 0.12f, 0.85f, 0.96f, 1.0f, 0.92f)
        addBox(list, 0.68f * ws, 0.58f * hs, 2.18f * ls, 0.44f * ws, 0.14f, 0.12f, 0.85f, 0.96f, 1.0f, 0.92f)

        // LED Taillight bar / Brake lights (emissive 0.55)
        addBox(list, 0f, 0.68f * hs, -2.18f * ls, 1.66f * ws, 0.13f, 0.10f, 1.0f, 0.12f, 0.18f, 0.55f)

        // Twin Exhaust tips (cyan-tinted emissive hints for nitro)
        addBox(list, -0.44f * ws, 0.28f * hs, -2.28f * ls, 0.22f, 0.16f, 0.16f, 0.0f, 0.88f, 1.0f, 0.92f)
        addBox(list, 0.44f * ws, 0.28f * hs, -2.28f * ls, 0.22f, 0.16f, 0.16f, 0.0f, 0.88f, 1.0f, 0.92f)

        val arr = FloatArray(list.size) { list[it] }
        return GlMesh(toFloatBuffer(arr), list.size / 10, 10)
    }

    private fun addBox(
        out: MutableList<Float>,
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, extra: Float
    ) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz

        fun face(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            ccx: Float, ccy: Float, ccz: Float,
            dx: Float, dy: Float, dz: Float,
            nx: Float, ny: Float, nz: Float
        ) {
            fun v(vx: Float, vy: Float, vz: Float) {
                out.add(vx); out.add(vy); out.add(vz)
                out.add(nx); out.add(ny); out.add(nz)
                out.add(r); out.add(g); out.add(b); out.add(extra)
            }
            v(ax, ay, az); v(bx, by, bz); v(ccx, ccy, ccz)
            v(ax, ay, az); v(ccx, ccy, ccz); v(dx, dy, dz)
        }

        // Front (+Z)
        face(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f)
        // Back (-Z)
        face(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f)
        // Top (+Y)
        face(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f)
        // Bottom (-Y)
        face(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f)
        // Right (+X)
        face(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f)
        // Left (-X)
        face(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f)
    }

    private fun parseHex(hex: String): FloatArray {
        return try {
            val c = Color.parseColor(hex)
            floatArrayOf(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
        } catch (_: Exception) {
            floatArrayOf(0f, 0.9f, 1f)
        }
    }

    private fun fbm2d(x: Float, y: Float, seed: Int): Float {
        var valSum = 0f
        var amp = 0.5f
        var freq = 1f
        for (i in 0 until 4) {
            valSum += amp * valueNoise(x * freq, y * freq, seed + i * 31)
            freq *= 2.02f
            amp *= 0.5f
        }
        return valSum
    }

    private fun valueNoise(x: Float, y: Float, seed: Int): Float {
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        val fx = x - ix
        val fy = y - iy
        val ux = fx * fx * (3f - 2f * fx)
        val uy = fy * fy * (3f - 2f * fy)
        val n00 = hash2(ix, iy, seed)
        val n10 = hash2(ix + 1, iy, seed)
        val n01 = hash2(ix, iy + 1, seed)
        val n11 = hash2(ix + 1, iy + 1, seed)
        val nx0 = n00 + (n10 - n00) * ux
        val nx1 = n01 + (n11 - n01) * ux
        return nx0 + (nx1 - nx0) * uy
    }

    private fun hash2(x: Int, y: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat()
    }

    private fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
