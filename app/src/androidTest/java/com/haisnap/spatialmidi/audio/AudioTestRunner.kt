package com.haisnap.spatialmidi.audio

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner

/**
 * Audio tests do not need the PICO spatial engine. Replacing the target Application keeps the
 * device test focused on AudioTrack and avoids waiting for an XR session to initialize.
 */
class AudioTestRunner : AndroidJUnitRunner() {
    override fun newApplication(
        cl: ClassLoader?,
        className: String?,
        context: Context?,
    ): Application = super.newApplication(cl, Application::class.java.name, context)
}
