package com.haisnap.spatialmidi.audio

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.haisnap.spatialmidi.domain.model.InstrumentId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(AndroidJUnit4::class)
class NativeSynthEngineInstrumentedTest {
    @Test
    fun noteWritesAudibleStereoPcmWithoutAudioErrors() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val errors = CopyOnWriteArrayList<String>()
        val activityScenario = ActivityScenario.launch(AudioFocusTestActivity::class.java)
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        val engine = NativeSynthEngine(context) { errors += it }

        try {
            engine.playNote(note = 60, instrument = InstrumentId.STUDIO_GRAND, volume = 0.8f)

            val deadline = System.currentTimeMillis() + 3_000
            var diagnostics = engine.diagnostics()
            while (diagnostics.renderedAudibleFrames == 0L && System.currentTimeMillis() < deadline) {
                Thread.sleep(25)
                diagnostics = engine.diagnostics()
            }

            assertTrue("AudioTrack should start", diagnostics.trackStarts > 0)
            assertTrue("The mixer should write PCM frames", diagnostics.renderedFrames > 0)
            assertTrue("The written PCM should contain an audible waveform", diagnostics.renderedAudibleFrames > 0)
            assertEquals(emptyList<String>(), errors)
            assertEquals(null, diagnostics.lastError)
        } finally {
            engine.close()
            activityScenario.close()
        }
    }
}
