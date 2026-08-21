package com.haisnap.spatialmidi.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.haisnap.spatialmidi.domain.model.InstrumentId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

class NativeSynthEngine {
    private val executor = Executors.newCachedThreadPool()
    private val voices = ConcurrentHashMap<Int, AtomicBoolean>()
    private val nextVoice = AtomicInteger(1)
    private val closed = AtomicBoolean(false)

    fun playNote(note: Int, instrument: InstrumentId, volume: Float) {
        submit(durationMs = if (instrument == InstrumentId.GLASS_BELL) 1_250 else 720) { t, duration ->
            val frequency = 440.0 * Math.pow(2.0, (note - 69) / 12.0)
            val envelope = noteEnvelope(t, duration, instrument)
            instrumentSample(instrument, frequency, t) * envelope * volume.coerceIn(0f, 1f) * 0.42
        }
    }

    fun playDrum(id: Int, volume: Float) {
        val duration = when (id) {
            3, 5 -> 680
            0 -> 460
            else -> 280
        }
        val random = Random((id * 97 + System.nanoTime()).toInt())
        var previousNoise = 0.0
        submit(durationMs = duration) { t, total ->
            val progress = t / total
            val noise = random.nextDouble(-1.0, 1.0)
            val highNoise = noise - previousNoise * 0.72
            previousNoise = noise
            val sample = when (id) {
                0 -> {
                    val frequency = 150.0 - 104.0 * progress
                    sin(2.0 * PI * frequency * t) * exp(-8.0 * progress)
                }
                1 -> (noise * 0.72 + sin(2.0 * PI * 185.0 * t) * 0.28) * exp(-12.0 * progress)
                2 -> highNoise * exp(-24.0 * progress)
                3 -> highNoise * exp(-6.0 * progress)
                4 -> {
                    val pulse = if (progress < 0.12 || progress in 0.2..0.31 || progress in 0.4..0.5) 1.0 else 0.28
                    noise * pulse * exp(-8.0 * progress)
                }
                5 -> (highNoise * 0.76 + sin(2.0 * PI * 780.0 * t) * 0.24) * exp(-4.5 * progress)
                6 -> sin(2.0 * PI * (118.0 - 38.0 * progress) * t) * exp(-7.0 * progress)
                else -> sin(2.0 * PI * (184.0 - 62.0 * progress) * t) * exp(-9.0 * progress)
            }
            sample * volume.coerceIn(0f, 1f) * 0.58
        }
    }

    fun playMetronome(accent: Boolean, volume: Float) {
        submit(durationMs = 72) { t, total ->
            val frequency = if (accent) 1_280.0 else 860.0
            sin(2.0 * PI * frequency * t) * exp(-9.0 * t / total) * volume.coerceIn(0f, 1f) * 0.3
        }
    }

    fun allNotesOff() {
        voices.values.forEach { it.set(false) }
        voices.clear()
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        allNotesOff()
        executor.shutdownNow()
    }

    private fun submit(durationMs: Int, sample: (timeSeconds: Double, durationSeconds: Double) -> Double) {
        if (closed.get()) return
        val voiceId = nextVoice.getAndIncrement()
        val running = AtomicBoolean(true)
        voices[voiceId] = running
        executor.execute {
            stream(durationMs, running, sample)
            voices.remove(voiceId)
        }
    }

    private fun stream(
        durationMs: Int,
        running: AtomicBoolean,
        sample: (timeSeconds: Double, durationSeconds: Double) -> Double,
    ) {
        val minBuffer = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferBytes = max(minBuffer, CHUNK_FRAMES * 4)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(bufferBytes)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()

        try {
            track.play()
            val totalFrames = (SAMPLE_RATE * durationMs / 1_000.0).toInt()
            val durationSeconds = durationMs / 1_000.0
            val buffer = ShortArray(CHUNK_FRAMES)
            var frame = 0
            while (frame < totalFrames && running.get() && !Thread.currentThread().isInterrupted) {
                val count = minOf(CHUNK_FRAMES, totalFrames - frame)
                for (index in 0 until count) {
                    val value = sample((frame + index).toDouble() / SAMPLE_RATE, durationSeconds)
                        .coerceIn(-1.0, 1.0)
                    buffer[index] = (value * Short.MAX_VALUE).toInt().toShort()
                }
                track.write(buffer, 0, count, AudioTrack.WRITE_BLOCKING)
                frame += count
            }
        } catch (_: IllegalStateException) {
            // The stream can be interrupted during panic/teardown.
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    private fun noteEnvelope(t: Double, duration: Double, instrument: InstrumentId): Double {
        val attack = when (instrument) {
            InstrumentId.FELT_KEYS -> 0.026
            InstrumentId.DRAWBAR_888 -> 0.04
            else -> 0.012
        }
        val release = when (instrument) {
            InstrumentId.GLASS_BELL -> 0.95
            InstrumentId.FELT_KEYS -> 0.55
            else -> 0.34
        }
        val attackGain = (t / attack).coerceIn(0.0, 1.0)
        val releaseStart = (duration - release).coerceAtLeast(attack)
        val releaseGain = if (t < releaseStart) 1.0 else ((duration - t) / release).coerceIn(0.0, 1.0)
        return attackGain * releaseGain * exp(-0.75 * t)
    }

    private fun instrumentSample(instrument: InstrumentId, frequency: Double, t: Double): Double =
        when (instrument) {
            InstrumentId.STUDIO_GRAND -> triangle(frequency, t) * 0.72 + sine(frequency * 2, t) * 0.2 + sine(frequency * 3, t) * 0.08
            InstrumentId.FELT_KEYS -> triangle(frequency, t) * 0.82 + sine(frequency * 2, t) * 0.14
            InstrumentId.ELECTRIC_73 -> sine(frequency, t) * 0.74 + triangle(frequency * 2, t) * 0.2 + sine(frequency * 4, t) * 0.06
            InstrumentId.DRAWBAR_888 -> sine(frequency * 0.5, t) * 0.24 + sine(frequency, t) * 0.56 + sine(frequency * 2, t) * 0.2
            InstrumentId.MIDNIGHT_BASS -> saw(frequency * 0.5, t) * 0.62 + square(frequency, t) * 0.14
            InstrumentId.GLASS_BELL -> sine(frequency, t) * 0.56 + sine(frequency * 2.76, t) * 0.22 + sine(frequency * 5.4, t) * 0.1
        }

    private fun sine(frequency: Double, t: Double): Double = sin(2.0 * PI * frequency * t)

    private fun triangle(frequency: Double, t: Double): Double = 2.0 / PI * kotlin.math.asin(sine(frequency, t))

    private fun saw(frequency: Double, t: Double): Double {
        val phase = frequency * t
        return 2.0 * (phase - floor(phase + 0.5))
    }

    private fun square(frequency: Double, t: Double): Double = if (sine(frequency, t) >= 0.0) 1.0 else -1.0

    companion object {
        private const val SAMPLE_RATE = 48_000
        private const val CHUNK_FRAMES = 512
    }
}
