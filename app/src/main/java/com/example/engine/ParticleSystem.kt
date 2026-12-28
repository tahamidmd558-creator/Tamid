package com.example.engine

import com.example.model.WeatherType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.random.Random

/**
 * High-performance pooled particle engine (zero allocations per frame).
 * Simulates tire smoke, canyon dust, collision sparks, nitro exhaust jets, rain streaks, and snowflakes.
 */
class ParticleSystem(private val maxParticles: Int = 520) {
    private val px = FloatArray(maxParticles)
    private val py = FloatArray(maxParticles)
    private val pz = FloatArray(maxParticles)
    private val vx = FloatArray(maxParticles)
    private val vy = FloatArray(maxParticles)
    private val vz = FloatArray(maxParticles)
    private val r = FloatArray(maxParticles)
    private val g = FloatArray(maxParticles)
    private val b = FloatArray(maxParticles)
    private val a = FloatArray(maxParticles)
    private val size = FloatArray(maxParticles)
    private val life = FloatArray(maxParticles)
    private val maxLife = FloatArray(maxParticles)
    private var cursor = 0

    // Separate weather pool for constant rain/snow around camera
    private val weatherCount = 260
    private val wx = FloatArray(weatherCount)
    private val wy = FloatArray(weatherCount)
    private val wz = FloatArray(weatherCount)
    private var weatherInitialized = false

    // Stride = 8 floats: x,y,z, r,g,b,a, size
    val fxData = FloatArray(maxParticles * 8)
    val weatherData = FloatArray(weatherCount * 8)
    val fxBuffer: FloatBuffer = ByteBuffer.allocateDirect(fxData.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()
    val weatherBuffer: FloatBuffer = ByteBuffer.allocateDirect(weatherData.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()

    var activeFxCount = 0
        private set
    var activeWeatherCount = 0
        private set

    fun emitExhaust(x: Float, y: Float, z: Float, dirX: Float, dirZ: Float, nitro: Boolean) {
        val count = if (nitro) 3 else 1
        for (i in 0 until count) {
            val idx = nextSlot()
            px[idx] = x + (Random.nextFloat() - 0.5f) * 0.4f
            py[idx] = y + (Random.nextFloat() - 0.5f) * 0.15f
            pz[idx] = z + (Random.nextFloat() - 0.5f) * 0.4f
            vx[idx] = -dirX * (if (nitro) 18f else 4f) + (Random.nextFloat() - 0.5f) * 2.2f
            vy[idx] = 0.6f + Random.nextFloat() * 1.4f
            vz[idx] = -dirZ * (if (nitro) 18f else 4f) + (Random.nextFloat() - 0.5f) * 2.2f
            if (nitro) {
                if (Random.nextFloat() < 0.65f) {
                    r[idx] = 0.05f; g[idx] = 0.90f; b[idx] = 1.0f; a[idx] = 0.95f
                } else {
                    r[idx] = 1.0f; g[idx] = 0.72f; b[idx] = 0.18f; a[idx] = 0.9f
                }
                size[idx] = 28f + Random.nextFloat() * 14f
                maxLife[idx] = 0.22f
            } else {
                r[idx] = 0.75f; g[idx] = 0.80f; b[idx] = 0.88f; a[idx] = 0.28f
                size[idx] = 16f + Random.nextFloat() * 10f
                maxLife[idx] = 0.34f
            }
            life[idx] = maxLife[idx]
        }
    }

    fun emitDriftSmoke(x: Float, y: Float, z: Float, tintR: Float, tintG: Float, tintB: Float) {
        val idx = nextSlot()
        px[idx] = x + (Random.nextFloat() - 0.5f) * 0.6f
        py[idx] = y + 0.15f
        pz[idx] = z + (Random.nextFloat() - 0.5f) * 0.6f
        vx[idx] = (Random.nextFloat() - 0.5f) * 2.8f
        vy[idx] = 1.4f + Random.nextFloat() * 1.9f
        vz[idx] = (Random.nextFloat() - 0.5f) * 2.8f
        r[idx] = tintR; g[idx] = tintG; b[idx] = tintB; a[idx] = 0.42f
        size[idx] = 34f + Random.nextFloat() * 20f
        maxLife[idx] = 0.75f + Random.nextFloat() * 0.35f
        life[idx] = maxLife[idx]
    }

    fun emitSparks(x: Float, y: Float, z: Float, count: Int = 10) {
        for (i in 0 until count) {
            val idx = nextSlot()
            px[idx] = x; py[idx] = y; pz[idx] = z
            vx[idx] = (Random.nextFloat() - 0.5f) * 18f
            vy[idx] = 4f + Random.nextFloat() * 12f
            vz[idx] = (Random.nextFloat() - 0.5f) * 18f
            r[idx] = 1.0f; g[idx] = 0.68f + Random.nextFloat() * 0.3f; b[idx] = 0.15f; a[idx] = 1f
            size[idx] = 14f + Random.nextFloat() * 9f
            maxLife[idx] = 0.32f + Random.nextFloat() * 0.22f
            life[idx] = maxLife[idx]
        }
    }

    fun update(dt: Float, camX: Float, camY: Float, camZ: Float, weather: WeatherType) {
        // Update FX pool
        var ptr = 0
        var count = 0
        for (i in 0 until maxParticles) {
            val l = life[i]
            if (l <= 0f) continue
            val nl = l - dt
            life[i] = nl
            if (nl <= 0f) continue

            px[i] += vx[i] * dt
            py[i] += vy[i] * dt
            pz[i] += vz[i] * dt
            vy[i] -= if (size[i] < 20f) 18f * dt else -0.6f * dt // sparks fall, smoke rises

            val fade = (nl / maxLife[i]).coerceIn(0f, 1f)
            fxData[ptr++] = px[i]; fxData[ptr++] = py[i]; fxData[ptr++] = pz[i]
            fxData[ptr++] = r[i]; fxData[ptr++] = g[i]; fxData[ptr++] = b[i]
            fxData[ptr++] = a[i] * fade
            fxData[ptr++] = size[i] * (0.75f + (1f - fade) * 0.65f)
            count++
        }
        activeFxCount = count
        fxBuffer.position(0)
        fxBuffer.put(fxData, 0, ptr)
        fxBuffer.position(0)

        // Update Weather pool (Rain / Snow)
        if (weather == WeatherType.RAIN || weather == WeatherType.SNOW) {
            if (!weatherInitialized) {
                for (i in 0 until weatherCount) {
                    wx[i] = camX + (Random.nextFloat() - 0.5f) * 65f
                    wy[i] = camY + Random.nextFloat() * 28f - 4f
                    wz[i] = camZ + (Random.nextFloat() - 0.5f) * 65f
                }
                weatherInitialized = true
            }
            val isRain = weather == WeatherType.RAIN
            val fallSpeed = if (isRain) 38f else 6.5f
            val windX = if (isRain) -4f else 2.6f
            var wp = 0
            for (i in 0 until weatherCount) {
                wy[i] -= fallSpeed * dt
                wx[i] += windX * dt
                if (!isRain) {
                    wx[i] += kotlin.math.sin(wy[i] * 0.4f + i) * 1.5f * dt
                }
                // Wrap box around moving camera
                if (wy[i] < camY - 8f) {
                    wy[i] = camY + 22f + Random.nextFloat() * 6f
                    wx[i] = camX + (Random.nextFloat() - 0.5f) * 62f
                    wz[i] = camZ + (Random.nextFloat() - 0.5f) * 62f
                }
                if (wx[i] < camX - 32f) wx[i] += 64f
                if (wx[i] > camX + 32f) wx[i] -= 64f
                if (wz[i] < camZ - 32f) wz[i] += 64f
                if (wz[i] > camZ + 32f) wz[i] -= 64f

                weatherData[wp++] = wx[i]; weatherData[wp++] = wy[i]; weatherData[wp++] = wz[i]
                if (isRain) {
                    weatherData[wp++] = 0.72f; weatherData[wp++] = 0.85f; weatherData[wp++] = 1.0f; weatherData[wp++] = 0.48f
                    weatherData[wp++] = 24f
                } else {
                    weatherData[wp++] = 0.96f; weatherData[wp++] = 0.98f; weatherData[wp++] = 1.0f; weatherData[wp++] = 0.78f
                    weatherData[wp++] = 11f
                }
            }
            activeWeatherCount = weatherCount
            weatherBuffer.position(0)
            weatherBuffer.put(weatherData, 0, wp)
            weatherBuffer.position(0)
        } else {
            activeWeatherCount = 0
            weatherInitialized = false
        }
    }

    fun clear() {
        life.fill(0f)
        activeFxCount = 0
        weatherInitialized = false
    }

    private fun nextSlot(): Int {
        val idx = cursor
        cursor = (cursor + 1) % maxParticles
        return idx
    }
}
