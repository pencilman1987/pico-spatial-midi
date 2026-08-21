package com.haisnap.spatialmidi.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Test

class ResolveMidiNoteUseCaseTest {
    private val useCase = ResolveMidiNoteUseCase()

    @Test
    fun `transposes a note and formats its label`() {
        assertEquals(ResolvedMidiNote(72, "C5"), useCase(baseNote = 60, transpose = 12))
    }

    @Test
    fun `clamps notes to the supported native synth range`() {
        assertEquals(108, useCase(baseNote = 100, transpose = 24).value)
        assertEquals(24, useCase(baseNote = 30, transpose = -24).value)
    }
}
