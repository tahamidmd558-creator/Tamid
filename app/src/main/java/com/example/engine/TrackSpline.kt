package com.example.engine

import com.example.model.TrackBiome
import com.example.model.TrackSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class TrackSample(
    val x: Float,
    val y: Float,
    val z: Float,
    val tx: Float, // tangent
    val ty: Float,
    val tz: Float,
    val rx: Float, // right vector
    val ry: Float,
    val rz: Float,
    val nx: Float, // up normal
    val ny: Float,
    val nz: Float,
    val bank: Float,
    val curvature: Float,
    val distance: Float
)

class TrackSpline(val spec: TrackSpec) {
    val samples: List<TrackSample>
    val totalLength: Float
    val miniMapPoints: List<Pair<Float, Float>> // normalized 0..1

    init {
        val controlPoints = buildControlPoints(spec)
        val denseCount = 320
        val raw = ArrayList<FloatArray>(denseCount)

        for (i in 0 until denseCount) {
            val u = (i.toFloat() / denseCount) * controlPoints.size
            val pIdx = u.toInt()
            val t = u - pIdx
            val p0 = controlPoints[(pIdx - 1 + controlPoints.size) % controlPoints.size]
            val p1 = controlPoints[pIdx % controlPoints.size]
            val p2 = controlPoints[(pIdx + 1) % controlPoints.size]
            val p3 = controlPoints[(pIdx + 2) % controlPoints.size]
            raw.add(catmullRom(p0, p1, p2, p3, t))
        }

        val built = ArrayList<TrackSample>(denseCount)
        var accDist = 0f
        for (i in 0 until denseCount) {
            val prev = raw[(i - 1 + denseCount) % denseCount]
            val cur = raw[i]
            val next = raw[(i + 1) % denseCount]

            if (i > 0) {
                val dx = cur[0] - prev[0]
                val dy = cur[1] - prev[1]
                val dz = cur[2] - prev[2]
                accDist += sqrt(dx * dx + dy * dy + dz * dz)
            }

            var tx = next[0] - prev[0]
            var ty = next[1] - prev[1]
            var tz = next[2] - prev[2]
            val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(0.001f)
            tx /= tLen; ty /= tLen; tz /= tLen

            // Curvature estimate for banking
            val d1x = cur[0] - prev[0]; val d1z = cur[2] - prev[2]
            val d2x = next[0] - cur[0]; val d2z = next[2] - cur[2]
            val crossY = d1x * d2z - d1z * d2x
            val curvature = (crossY / ((d1x * d1x + d1z * d1z).coerceAtLeast(0.1f))).coerceIn(-0.45f, 0.45f)
            val bank = (curvature * 0.65f).coerceIn(-0.22f, 0.22f)

            // Right = normalize(tangent x worldUp)
            var rx = -tz
            var ry = 0f
            var rz = tx
            val rLen = sqrt(rx * rx + rz * rz).coerceAtLeast(0.001f)
            rx /= rLen; rz /= rLen

            // Apply bank tilt
            val cb = cos(bank)
            val sb = sin(bank)
            val brx = rx * cb
            val bry = sb
            val brz = rz * cb

            // Up normal = right x tangent
            var nx = bry * tz - brz * ty
            var ny = brz * tx - brx * tz
            var nz = brx * ty - bry * tx
            if (ny < 0f) { nx = -nx; ny = -ny; nz = -nz }
            val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.001f)
            nx /= nLen; ny /= nLen; nz /= nLen

            built.add(
                TrackSample(
                    cur[0], cur[1], cur[2],
                    tx, ty, tz,
                    brx, bry, brz,
                    nx, ny, nz,
                    bank, curvature, accDist
                )
            )
        }
        val last = raw.last()
        val first = raw.first()
        val closeDx = first[0] - last[0]
        val closeDy = first[1] - last[1]
        val closeDz = first[2] - last[2]
        totalLength = accDist + sqrt(closeDx * closeDx + closeDy * closeDy + closeDz * closeDz)
        samples = built

        // Normalize minimap coordinates
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minZ = Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        samples.forEach {
            minX = min(minX, it.x); maxX = max(maxX, it.x)
            minZ = min(minZ, it.z); maxZ = max(maxZ, it.z)
        }
        val span = max(maxX - minX, maxZ - minZ).coerceAtLeast(1f)
        val padX = (span - (maxX - minX)) * 0.5f
        val padZ = (span - (maxZ - minZ)) * 0.5f
        miniMapPoints = samples.filterIndexed { idx, _ -> idx % 3 == 0 }.map {
            Pair((it.x - minX + padX) / span, (it.z - minZ + padZ) / span)
        }
    }

    fun sampleAtProgress(progress01: Float): TrackSample {
        val wrapped = ((progress01 % 1f) + 1f) % 1f
        val fIdx = wrapped * samples.size
        val i0 = fIdx.toInt() % samples.size
        val i1 = (i0 + 1) % samples.size
        val t = fIdx - fIdx.toInt()
        val a = samples[i0]
        val b = samples[i1]
        return TrackSample(
            x = lerp(a.x, b.x, t),
            y = lerp(a.y, b.y, t),
            z = lerp(a.z, b.z, t),
            tx = lerp(a.tx, b.tx, t),
            ty = lerp(a.ty, b.ty, t),
            tz = lerp(a.tz, b.tz, t),
            rx = lerp(a.rx, b.rx, t),
            ry = lerp(a.ry, b.ry, t),
            rz = lerp(a.rz, b.rz, t),
            nx = lerp(a.nx, b.nx, t),
            ny = lerp(a.ny, b.ny, t),
            nz = lerp(a.nz, b.nz, t),
            bank = lerp(a.bank, b.bank, t),
            curvature = lerp(a.curvature, b.curvature, t),
            distance = lerp(a.distance, b.distance, t)
        )
    }

    fun sampleAtDistance(distMeters: Float): TrackSample {
        val p = ((distMeters / totalLength) % 1f + 1f) % 1f
        return sampleAtProgress(p)
    }

    /** Distance from world point (x,z) to nearest track centerline point and its sample. */
    fun nearestRoadDistance(x: Float, z: Float): Pair<Float, Float> {
        var bestDistSq = Float.MAX_VALUE
        var bestY = 0f
        for (i in samples.indices step 2) {
            val s = samples[i]
            val dx = x - s.x
            val dz = z - s.z
            val d2 = dx * dx + dz * dz
            if (d2 < bestDistSq) {
                bestDistSq = d2
                bestY = s.y
            }
        }
        return Pair(sqrt(bestDistSq), bestY)
    }

    private fun buildControlPoints(spec: TrackSpec): List<FloatArray> {
        val count = 18
        val radiusX = 210f * if (spec.biome == TrackBiome.NEON_HARBOR) 1.05f else 1.0f
        val radiusZ = 165f * if (spec.biome == TrackBiome.ALPINE_SNOW) 1.15f else 1.0f
        val rng = Random(spec.seed)
        val phaseA = rng.nextFloat() * 6.28f
        val phaseB = rng.nextFloat() * 6.28f
        val points = ArrayList<FloatArray>(count)

        for (i in 0 until count) {
            val angle = (i.toFloat() / count) * (2f * PI.toFloat())
            val lobe = 1f + 0.28f * spec.curvatureScale * sin(angle * 3f + phaseA) +
                0.15f * spec.curvatureScale * cos(angle * 2f + phaseB)
            val x = cos(angle) * radiusX * lobe
            val z = sin(angle) * radiusZ * lobe
            val elev = when (spec.biome) {
                TrackBiome.ALPINE_SNOW -> 8f + 12f * sin(angle * 2f + phaseA) + 4f * cos(angle * 4f)
                TrackBiome.RED_CANYON -> 4f + 7f * sin(angle * 3f + phaseB)
                TrackBiome.VOLCANIC_RIDGE -> 6f + 10f * cos(angle * 2f + phaseA)
                TrackBiome.NEON_HARBOR -> 3f + 3.5f * sin(angle * 2f)
                else -> 3f + 6f * sin(angle * 2f + phaseA)
            }
            points.add(floatArrayOf(x, elev, z))
        }
        return points
    }

    private fun catmullRom(p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray, t: Float): FloatArray {
        val t2 = t * t
        val t3 = t2 * t
        val out = FloatArray(3)
        for (i in 0..2) {
            out[i] = 0.5f * (
                (2f * p1[i]) +
                    (-p0[i] + p2[i]) * t +
                    (2f * p0[i] - 5f * p1[i] + 4f * p2[i] - p3[i]) * t2 +
                    (-p0[i] + 3f * p1[i] - 3f * p2[i] + p3[i]) * t3
                )
        }
        return out
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}
