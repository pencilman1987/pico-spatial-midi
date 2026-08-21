package com.haisnap.spatialmidi.domain.model

enum class InstrumentId {
    STUDIO_GRAND,
    FELT_KEYS,
    ELECTRIC_73,
    DRAWBAR_888,
    MIDNIGHT_BASS,
    GLASS_BELL,
}

data class InstrumentPreset(
    val id: InstrumentId,
    val name: String,
    val family: String,
)

data class DrumPad(
    val id: Int,
    val label: String,
    val name: String,
)

sealed interface TakeEvent {
    val atMs: Long

    data class Note(
        val note: Int,
        val instrument: InstrumentId,
        override val atMs: Long,
    ) : TakeEvent

    data class Drum(
        val drumId: Int,
        override val atMs: Long,
    ) : TakeEvent
}
