package com.haisnap.spatialmidi.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import com.haisnap.spatialmidi.domain.model.InstrumentId
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

class NativeSynthEngine(
    context: Context,
    private val onError: (String) -> Unit = {},
) {
    private val audioManager = context.applicationContext.getSystemService(AudioManager::class.java)
    private val voiceLock = Object()
    private val voices = mutableListOf<SynthVoice>()
    private val closed = AtomicBoolean(false)
    private val renderedFrames = AtomicLong(0)
    private val renderedAudibleFrames = AtomicLong(0)
    private val trackStarts = AtomicInteger(0)
    private val lastError = AtomicReference<String?>(null)

    @Volatile
    private var focusHeld = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> focusHeld = true
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            -> {
                focusHeld = false
                allNotesOff()
            }
        }
    }

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(AUDIO_ATTRIBUTES)
        .setOnAudioFocusChangeListener(focusChangeListener)
        .setWillPauseWhenDucked(false)
        .build()

    private val mixerThread = Thread(::mixerLoop, "SpatialMidiMixer").apply {
        isDaemon = true
        start()
    }

    fun playNote(note: Int, instrument: InstrumentId, volume: Float) {
        requestAudioFocus()
        enqueue(
            NoteVoice(
                token = null,
                note = note,
                instrument = instrument,
                volume = volume.coerceIn(0f, 1f),
                held = false,
            ),
        )
        Log.d(TAG, "Queued note=$note instrument=$instrument volume=$volume")
    }

    fun noteOn(token: Long, note: Int, instrument: InstrumentId, volume: Float) {
        requestAudioFocus()
        synchronized(voiceLock) {
            voices.removeAll { it is NoteVoice && it.token == token }
            voices += NoteVoice(token, note, instrument, volume.coerceIn(0f, 1f), held = true)
            voiceLock.notifyAll()
        }
        Log.d(TAG, "Started held note token=$token note=$note instrument=$instrument")
    }

    fun noteOff(token: Long) {
        synchronized(voiceLock) {
            voices.filterIsInstance<NoteVoice>().filter { it.token == token }.forEach { it.release() }
        }
    }

    fun playDrum(id: Int, volume: Float) {
        requestAudioFocus()
        enqueue(DrumVoice(id, volume.coerceIn(0f, 1f)))
    }

    fun playMetronome(accent: Boolean, volume: Float) {
        requestAudioFocus()
        enqueue(MetronomeVoice(accent, volume.coerceIn(0f, 1f)))
    }

    fun allNotesOff() {
        synchronized(voiceLock) {
            voices.clear()
            voiceLock.notifyAll()
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        allNotesOff()
        mixerThread.interrupt()
        if (focusHeld) {
            audioManager.abandonAudioFocusRequest(focusRequest)
            focusHeld = false
        }
    }

    fun diagnostics(): AudioDiagnostics =
        synchronized(voiceLock) {
            AudioDiagnostics(
                renderedFrames = renderedFrames.get(),
                renderedAudibleFrames = renderedAudibleFrames.get(),
                trackStarts = trackStarts.get(),
                queuedVoices = voices.size,
                lastError = lastError.get(),
            )
        }

    private fun enqueue(voice: SynthVoice) {
        if (closed.get()) return
        synchronized(voiceLock) {
            voices += voice
            voiceLock.notifyAll()
        }
    }

    private fun requestAudioFocus() {
        if (focusHeld || closed.get()) return
        val result = audioManager.requestAudioFocus(focusRequest)
        focusHeld = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!focusHeld) reportError("无法获取音频焦点")
    }

    private fun mixerLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        while (!closed.get()) {
            synchronized(voiceLock) {
                while (voices.isEmpty() && !closed.get()) {
                    try {
                        voiceLock.wait()
                    } catch (_: InterruptedException) {
                        if (closed.get()) return
                    }
                }
            }
            if (closed.get()) return

            try {
                streamActiveSession()
            } catch (error: Throwable) {
                if (closed.get()) return
                reportError(error.message ?: error.javaClass.simpleName)
                Log.e(TAG, "Audio output session failed", error)
                try {
                    Thread.sleep(RETRY_DELAY_MS)
                } catch (_: InterruptedException) {
                    if (closed.get()) return
                }
            }
        }
    }

    private fun streamActiveSession() {
        val track = createAudioTrack()
        val buffer = ShortArray(CHUNK_FRAMES * CHANNEL_COUNT)
        var started = false
        var idleFrames = 0

        try {
            while (!closed.get() && idleFrames < IDLE_TIMEOUT_FRAMES) {
                val rendered = renderStereoBuffer(buffer)
                val writtenShorts = track.write(buffer, 0, buffer.size, AudioTrack.WRITE_BLOCKING)
                if (writtenShorts <= 0) error("AudioTrack.write failed with code $writtenShorts")

                if (!started) {
                    // Queue real PCM before play(); this avoids a first-buffer underrun on PICO routes.
                    track.play()
                    started = true
                    trackStarts.incrementAndGet()
                    lastError.set(null)
                    Log.i(TAG, "Stereo audio output started; bufferFrames=${track.bufferSizeInFrames}")
                }

                renderedFrames.addAndGet((writtenShorts / CHANNEL_COUNT).toLong())
                renderedAudibleFrames.addAndGet(rendered.audibleFrames.toLong())
                idleFrames = if (rendered.hasVoices) 0 else idleFrames + CHUNK_FRAMES
            }
        } finally {
            runCatching { if (started) track.stop() }
            runCatching { track.flush() }
            track.release()
        }
    }

    private fun createAudioTrack(): AudioTrack {
        val minBufferBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        check(minBufferBytes > 0) { "Unsupported stereo AudioTrack configuration: $minBufferBytes" }

        val bufferBytes = max(minBufferBytes * 2, CHUNK_FRAMES * BYTES_PER_FRAME * 4)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AUDIO_ATTRIBUTES)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(bufferBytes)
            .build()

        check(track.state == AudioTrack.STATE_INITIALIZED) {
            track.release()
            "AudioTrack did not initialize"
        }
        return track
    }

    private fun renderStereoBuffer(buffer: ShortArray): RenderResult =
        synchronized(voiceLock) {
            var audibleFrames = 0
            for (frameIndex in 0 until CHUNK_FRAMES) {
                var mixed = 0.0
                val iterator = voices.iterator()
                while (iterator.hasNext()) {
                    val voice = iterator.next()
                    mixed += voice.nextSample()
                    if (voice.finished) iterator.remove()
                }

                val limited = mixed.coerceIn(-0.92, 0.92)
                if (kotlin.math.abs(limited) > AUDIBLE_THRESHOLD) audibleFrames += 1
                val pcm = (limited * Short.MAX_VALUE).toInt().toShort()
                val outputIndex = frameIndex * CHANNEL_COUNT
                buffer[outputIndex] = pcm
                buffer[outputIndex + 1] = pcm
            }
            RenderResult(audibleFrames = audibleFrames, hasVoices = voices.isNotEmpty())
        }

    private fun reportError(message: String) {
        lastError.set(message)
        onError(message)
    }

    private interface SynthVoice {
        val finished: Boolean
        fun nextSample(): Double
    }

    private inner class NoteVoice(
        val token: Long?,
        note: Int,
        private val instrument: InstrumentId,
        private val volume: Float,
        private val held: Boolean,
    ) : SynthVoice {
        private val frequency = 440.0 * Math.pow(2.0, (note - 69) / 12.0)
        private val oneShotSeconds = if (instrument == InstrumentId.GLASS_BELL) 1.25 else 0.72
        private val releaseSeconds = when (instrument) {
            InstrumentId.GLASS_BELL -> 0.95
            InstrumentId.FELT_KEYS -> 0.55
            else -> 0.34
        }
        private val releaseFrames = (SAMPLE_RATE * releaseSeconds).toInt()
        private val maximumFrames = SAMPLE_RATE * MAX_HELD_NOTE_SECONDS
        private var frame = 0
        private var releasedAtFrame: Int? = if (held) null else (SAMPLE_RATE * (oneShotSeconds - releaseSeconds)).toInt()

        override val finished: Boolean
            get() {
                val releasedAt = releasedAtFrame
                return frame >= maximumFrames || (releasedAt != null && frame - releasedAt >= releaseFrames)
            }

        fun release() {
            if (releasedAtFrame == null) releasedAtFrame = frame
        }

        override fun nextSample(): Double {
            if (finished) return 0.0
            val timeSeconds = frame.toDouble() / SAMPLE_RATE
            val releasedAt = releasedAtFrame
            val releaseGain = if (releasedAt == null) {
                1.0
            } else {
                (1.0 - (frame - releasedAt).toDouble() / releaseFrames).coerceIn(0.0, 1.0)
            }
            frame += 1
            return instrumentSample(instrument, frequency, timeSeconds) *
                noteAttackAndBodyEnvelope(timeSeconds, instrument) *
                releaseGain *
                volume * 0.42
        }
    }

    private class DrumVoice(
        private val id: Int,
        private val volume: Float,
    ) : SynthVoice {
        private val durationMs = when (id) {
            3, 5 -> 680
            0 -> 460
            else -> 280
        }
        private val totalFrames = SAMPLE_RATE * durationMs / 1_000
        private val random = Random((id * 97 + System.nanoTime()).toInt())
        private var previousNoise = 0.0
        private var frame = 0

        override val finished: Boolean
            get() = frame >= totalFrames

        override fun nextSample(): Double {
            if (finished) return 0.0
            val timeSeconds = frame.toDouble() / SAMPLE_RATE
            val progress = frame.toDouble() / totalFrames
            frame += 1
            val noise = random.nextDouble(-1.0, 1.0)
            val highNoise = noise - previousNoise * 0.72
            previousNoise = noise
            val sample = when (id) {
                0 -> {
                    val frequency = 150.0 - 104.0 * progress
                    sin(2.0 * PI * frequency * timeSeconds) * exp(-8.0 * progress)
                }
                1 -> (noise * 0.72 + sin(2.0 * PI * 185.0 * timeSeconds) * 0.28) * exp(-12.0 * progress)
                2 -> highNoise * exp(-24.0 * progress)
                3 -> highNoise * exp(-6.0 * progress)
                4 -> {
                    val pulse = if (progress < 0.12 || progress in 0.2..0.31 || progress in 0.4..0.5) 1.0 else 0.28
                    noise * pulse * exp(-8.0 * progress)
                }
                5 -> (highNoise * 0.76 + sin(2.0 * PI * 780.0 * timeSeconds) * 0.24) * exp(-4.5 * progress)
                6 -> sin(2.0 * PI * (118.0 - 38.0 * progress) * timeSeconds) * exp(-7.0 * progress)
                else -> sin(2.0 * PI * (184.0 - 62.0 * progress) * timeSeconds) * exp(-9.0 * progress)
            }
            return sample * volume * 0.58
        }
    }

    private class MetronomeVoice(
        accent: Boolean,
        private val volume: Float,
    ) : SynthVoice {
        private val frequency = if (accent) 1_280.0 else 860.0
        private val totalFrames = SAMPLE_RATE * 72 / 1_000
        private var frame = 0

        override val finished: Boolean
            get() = frame >= totalFrames

        override fun nextSample(): Double {
            if (finished) return 0.0
            val timeSeconds = frame.toDouble() / SAMPLE_RATE
            val progress = frame.toDouble() / totalFrames
            frame += 1
            return sin(2.0 * PI * frequency * timeSeconds) * exp(-9.0 * progress) * volume * 0.3
        }
    }

    private fun noteAttackAndBodyEnvelope(t: Double, instrument: InstrumentId): Double {
        val attack = when (instrument) {
            InstrumentId.FELT_KEYS -> 0.026
            InstrumentId.DRAWBAR_888 -> 0.04
            else -> 0.012
        }
        val attackGain = (t / attack).coerceIn(0.0, 1.0)
        val bodyDecay = when (instrument) {
            InstrumentId.DRAWBAR_888 -> exp(-0.08 * t)
            InstrumentId.MIDNIGHT_BASS -> exp(-0.32 * t)
            InstrumentId.GLASS_BELL -> exp(-0.72 * t)
            else -> exp(-0.5 * t)
        }
        return attackGain * bodyDecay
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

    private fun triangle(frequency: Double, t: Double): Double = 2.0 / PI * asin(sine(frequency, t))

    private fun saw(frequency: Double, t: Double): Double {
        val phase = frequency * t
        return 2.0 * (phase - floor(phase + 0.5))
    }

    private fun square(frequency: Double, t: Double): Double = if (sine(frequency, t) >= 0.0) 1.0 else -1.0

    data class AudioDiagnostics(
        val renderedFrames: Long,
        val renderedAudibleFrames: Long,
        val trackStarts: Int,
        val queuedVoices: Int,
        val lastError: String?,
    )

    private data class RenderResult(val audibleFrames: Int, val hasVoices: Boolean)

    companion object {
        private const val TAG = "SpatialMidiAudio"
        private const val SAMPLE_RATE = 48_000
        private const val CHANNEL_COUNT = 2
        private const val BYTES_PER_FRAME = CHANNEL_COUNT * 2
        private const val CHUNK_FRAMES = 512
        private const val IDLE_TIMEOUT_FRAMES = SAMPLE_RATE / 2
        private const val RETRY_DELAY_MS = 120L
        private const val AUDIBLE_THRESHOLD = 0.0005
        private const val MAX_HELD_NOTE_SECONDS = 20

        private val AUDIO_ATTRIBUTES = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }
}
