package com.haisnap.spatialmidi.domain.usecase

data class ResolvedMidiNote(
    val value: Int,
    val label: String,
)

class ResolveMidiNoteUseCase {
    operator fun invoke(baseNote: Int, transpose: Int): ResolvedMidiNote {
        val note = (baseNote + transpose).coerceIn(MIN_NOTE, MAX_NOTE)
        return ResolvedMidiNote(note, name(note))
    }

    fun name(note: Int): String {
        val names = listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")
        return "${names[Math.floorMod(note, 12)]}${Math.floorDiv(note, 12) - 1}"
    }

    companion object {
        const val MIN_NOTE = 24
        const val MAX_NOTE = 108
    }
}
