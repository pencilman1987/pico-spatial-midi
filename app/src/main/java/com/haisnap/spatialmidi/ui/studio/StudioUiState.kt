package com.haisnap.spatialmidi.ui.studio

import com.haisnap.spatialmidi.domain.model.DrumPad
import com.haisnap.spatialmidi.domain.model.InstrumentId
import com.haisnap.spatialmidi.domain.model.InstrumentPreset

data class StudioUiState(
    val instruments: List<InstrumentPreset> = emptyList(),
    val drums: List<DrumPad> = emptyList(),
    val selectedInstrumentIndex: Int = 0,
    val volume: Float = 0.62f,
    val bpm: Int = 112,
    val transpose: Int = 0,
    val activeNotes: Set<Int> = emptySet(),
    val harmonicTraces: List<HarmonicTrace> = emptyList(),
    val currentBeat: Int = -1,
    val isMetronomeOn: Boolean = false,
    val isRecording: Boolean = false,
    val isPlaying: Boolean = false,
    val takeCount: Int = 0,
    val takeDurationMs: Long = 0,
    val helpVisible: Boolean = false,
    val overwriteDialogVisible: Boolean = false,
    val statusMessage: String = "首次按键启动音频",
) {
    val selectedInstrument: InstrumentPreset?
        get() = instruments.getOrNull(selectedInstrumentIndex)

    val takeReady: Boolean
        get() = takeCount > 0 && !isRecording

    val transposeLabel: String
        get() = if (transpose == 0) "原调" else "${if (transpose > 0) "+" else ""}${transpose / 12} 八度"
}

data class HarmonicTrace(
    val id: Long,
    val note: Int,
    val velocity: Float,
    val startedAtMs: Long,
    val durationMs: Long = 0L,
    val active: Boolean = true,
)

sealed interface StudioEvent {
    data object NextInstrument : StudioEvent
    data class SetVolume(val value: Float) : StudioEvent
    data class SetBpm(val value: Int) : StudioEvent
    data class ChangeOctave(val delta: Int) : StudioEvent
    data class PlayNote(val baseNote: Int) : StudioEvent
    data class NoteDown(val baseNote: Int, val pointerId: Long, val velocity: Float = 0.78f) : StudioEvent
    data class NoteUp(val pointerId: Long) : StudioEvent
    data class TriggerDrum(val drumId: Int) : StudioEvent
    data object ToggleMetronome : StudioEvent
    data object ToggleRecording : StudioEvent
    data object ConfirmNewRecording : StudioEvent
    data object DismissOverwriteDialog : StudioEvent
    data object TogglePlayback : StudioEvent
    data object ExportTake : StudioEvent
    data class ExportCompleted(val path: String) : StudioEvent
    data class AudioError(val message: String) : StudioEvent
    data class SceneError(val message: String) : StudioEvent
    data object Panic : StudioEvent
    data object ToggleHelp : StudioEvent
}

sealed interface PerformanceCommand {
    data class PlayNote(
        val note: Int,
        val instrument: InstrumentId,
        val volume: Float,
    ) : PerformanceCommand

    data class NoteOn(
        val token: Long,
        val note: Int,
        val instrument: InstrumentId,
        val volume: Float,
    ) : PerformanceCommand

    data class NoteOff(val token: Long) : PerformanceCommand

    data class PlayDrum(val drumId: Int, val volume: Float) : PerformanceCommand
    data class PlayMetronome(val accent: Boolean, val volume: Float) : PerformanceCommand
    data object StopAll : PerformanceCommand
    data class SaveTake(val json: String) : PerformanceCommand
}
