package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-asset synthesized motorsport audio engine.
 * Generates RPM-reactive dual-harmonic engine roar, turbo whine, tire drift hiss, and nitro rush.
 */
class RaceAudioEngine {
    private var audioTrack: AudioTrack? = null
    private var synthJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)

    @Volatile private var rpmNormalized = 0.2f
    @Volatile private var driftIntensity = 0f
    @Volatile private var nitroActive = false
    @Volatile private var collisionPulse = 0f
    @Volatile private var beepFreq = 0f
    @Volatile private var beepFramesRemaining = 0
    @Volatile var muted = false

    private val sampleRate = 22050

    fun start() {
        if (synthJob?.isActive == true) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Exception) {
            return
        }
        audioTrack = track
        try {
            track.play()
        } catch (_: Exception) {
            return
        }

        synthJob = scope.launch {
            val chunk = ShortArray(512)
            var phase1 = 0.0
            var phase2 = 0.0
            var turboPhase = 0.0
            var beepPhase = 0.0
            var noiseFilter = 0.0

            while (isActive) {
                if (muted) {
                    chunk.fill(0)
                    try {
                        track.write(chunk, 0, chunk.size)
                    } catch (_: Exception) {
                        break
                    }
                    continue
                }

                val rpm = rpmNormalized.coerceIn(0f, 1.3f)
                val drift = driftIntensity.coerceIn(0f, 1f)
                val nitro = nitroActive
                var hit = collisionPulse
                collisionPulse *= 0.85f

                val baseFreq = 58.0 + rpm * 195.0 + if (nitro) 48.0 else 0.0
                val turboFreq = 520.0 + rpm * 1480.0

                for (i in chunk.indices) {
                    phase1 += 2.0 * PI * baseFreq / sampleRate
                    phase2 += 2.0 * PI * (baseFreq * 1.995) / sampleRate
                    turboPhase += 2.0 * PI * turboFreq / sampleRate
                    if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                    if (phase2 > 2.0 * PI) phase2 -= 2.0 * PI
                    if (turboPhase > 2.0 * PI) turboPhase -= 2.0 * PI

                    // Rich boxer/V8 harmonic blend
                    var sample = (sin(phase1) * 0.45 + sin(phase2) * 0.25 + sin(phase1 * 0.5) * 0.22) * (0.12 + rpm * 0.14)
                    // Turbo spool whine
                    sample += sin(turboPhase) * (0.015 + rpm * 0.03 + if (nitro) 0.05 else 0.0)

                    // Tire screech + nitro rush filtered noise
                    val rawNoise = Random.nextDouble() * 2.0 - 1.0
                    noiseFilter = noiseFilter * 0.72 + rawNoise * 0.28
                    if (drift > 0.05f) {
                        sample += (rawNoise - noiseFilter) * drift * 0.18
                    }
                    if (nitro) {
                        sample += noiseFilter * 0.16
                    }
                    if (hit > 0.01f) {
                        sample += noiseFilter * hit * 0.55
                        hit *= 0.992f
                    }

                    // Countdown / lap chime beep
                    if (beepFramesRemaining > 0) {
                        beepPhase += 2.0 * PI * beepFreq / sampleRate
                        sample += sin(beepPhase) * 0.22
                        beepFramesRemaining--
                    }

                    val clamped = (sample.coerceIn(-0.92, 0.92) * Short.MAX_VALUE).toInt().toShort()
                    chunk[i] = clamped
                }

                try {
                    track.write(chunk, 0, chunk.size)
                } catch (_: Exception) {
                    break
                }
            }
        }
    }

    fun updateTelemetry(rpm: Float, drift: Float, nitro: Boolean) {
        rpmNormalized = rpm
        driftIntensity = drift
        nitroActive = nitro
    }

    fun triggerCollision(intensity: Float = 0.7f) {
        collisionPulse = intensity.coerceIn(0.15f, 1.0f)
    }

    fun triggerBeep(high: Boolean = false) {
        beepFreq = if (high) 880f else 440f
        beepFramesRemaining = if (high) 4200 else 2400
    }

    fun stop() {
        synthJob?.cancel()
        synthJob = null
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
    }
}
