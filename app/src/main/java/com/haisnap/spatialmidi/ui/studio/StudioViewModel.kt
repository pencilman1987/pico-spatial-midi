package com.haisnap.spatialmidi.ui.studio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.haisnap.spatialmidi.data.repository.DefaultPerformanceRepository
import com.haisnap.spatialmidi.data.repository.PerformanceRepository
import com.haisnap.spatialmidi.domain.model.TakeEvent
import com.haisnap.spatialmidi.domain.usecase.ResolveMidiNoteUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class StudioViewModel(
    private val repository: PerformanceRepository,
    private val resolveMidiNote: ResolveMidiNoteUseCase,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val _state = MutableStateFlow(
        StudioUiState(
            instruments = repository.instruments(),
            drums = repository.drums(),
        ),
    )
    val state: StateFlow<StudioUiState> = _state.asStateFlow()

    private val _commands = MutableSharedFlow<PerformanceCommand>(extraBufferCapacity = 64)
    val commands: SharedFlow<PerformanceCommand> = _commands.asSharedFlow()

    private val takeEvents = mutableListOf<TakeEvent>()
    private var recordStartedAt = 0L
    private var metronomeJob: Job? = null
    private var playbackJob: Job? = null
    private var noteVisualJob: Job? = null

    fun onEvent(event: StudioEvent) {
        when (event) {
            StudioEvent.NextInstrument -> nextInstrument()
            is StudioEvent.SetVolume -> _state.update { it.copy(volume = event.value.coerceIn(0f, 1f)) }
            is StudioEvent.SetBpm -> setBpm(event.value)
            is StudioEvent.ChangeOctave -> changeOctave(event.delta)
            is StudioEvent.PlayNote -> playNote(event.baseNote)
            is StudioEvent.TriggerDrum -> triggerDrum(event.drumId)
            StudioEvent.ToggleMetronome -> toggleMetronome()
            StudioEvent.ToggleRecording -> toggleRecording()
            StudioEvent.TogglePlayback -> togglePlayback()
            StudioEvent.ExportTake -> exportTake()
            is StudioEvent.ExportCompleted -> _state.update { it.copy(statusMessage = "录音已保存：${event.path}") }
            is StudioEvent.AudioError -> _state.update { it.copy(statusMessage = "音频错误：${event.message}") }
            StudioEvent.Panic -> panic()
            StudioEvent.ToggleHelp -> _state.update { it.copy(helpVisible = !it.helpVisible) }
        }
    }

    private fun nextInstrument() {
        _state.update { current ->
            val next = if (current.instruments.isEmpty()) 0 else (current.selectedInstrumentIndex + 1) % current.instruments.size
            current.copy(selectedInstrumentIndex = next)
        }
    }

    private fun setBpm(value: Int) {
        _state.update { it.copy(bpm = value.coerceIn(40, 220)) }
        if (_state.value.isMetronomeOn) startMetronome()
    }

    private fun changeOctave(delta: Int) {
        _state.update { it.copy(transpose = (it.transpose + delta * 12).coerceIn(-24, 24)) }
    }

    private fun playNote(baseNote: Int) {
        val current = _state.value
        val resolved = resolveMidiNote(baseNote, current.transpose)
        val instrument = current.selectedInstrument ?: return
        _commands.tryEmit(
            PerformanceCommand.PlayNote(
                note = resolved.value,
                instrument = instrument.id,
                volume = current.volume,
            ),
        )
        record(TakeEvent.Note(resolved.value, instrument.id, elapsedRecordingTime()))
        _state.update { it.copy(activeNote = resolved.value, statusMessage = "${resolved.label} · ${instrument.name}") }
        noteVisualJob?.cancel()
        noteVisualJob = viewModelScope.launch {
            delay(320)
            _state.update { it.copy(activeNote = null) }
        }
    }

    private fun triggerDrum(drumId: Int) {
        val current = _state.value
        if (current.drums.none { it.id == drumId }) return
        _commands.tryEmit(PerformanceCommand.PlayDrum(drumId, current.volume))
        record(TakeEvent.Drum(drumId, elapsedRecordingTime()))
        val label = current.drums.first { it.id == drumId }.label
        _state.update { it.copy(statusMessage = "$label · 离线合成") }
    }

    private fun toggleMetronome() {
        if (_state.value.isMetronomeOn) {
            metronomeJob?.cancel()
            metronomeJob = null
            _state.update { it.copy(isMetronomeOn = false, currentBeat = -1) }
        } else {
            _state.update { it.copy(isMetronomeOn = true) }
            startMetronome()
        }
    }

    private fun startMetronome() {
        metronomeJob?.cancel()
        metronomeJob = viewModelScope.launch {
            var beat = 0
            while (true) {
                val current = _state.value
                _commands.emit(PerformanceCommand.PlayMetronome(beat == 0, current.volume))
                _state.update { it.copy(currentBeat = beat) }
                beat = (beat + 1) % 4
                delay(60_000L / current.bpm)
            }
        }
    }

    private fun toggleRecording() {
        if (_state.value.isRecording) stopRecording() else startRecording()
    }

    private fun startRecording() {
        playbackJob?.cancel()
        takeEvents.clear()
        recordStartedAt = clock()
        _state.update {
            it.copy(
                isRecording = true,
                isPlaying = false,
                takeCount = 0,
                takeDurationMs = 0,
                statusMessage = "正在录音",
            )
        }
    }

    private fun stopRecording() {
        val duration = (clock() - recordStartedAt).coerceAtLeast(_state.value.takeDurationMs)
        _state.update { it.copy(isRecording = false, takeDurationMs = duration, statusMessage = "录音已就绪") }
    }

    private fun togglePlayback() {
        if (_state.value.isPlaying) {
            stopPlayback()
            return
        }
        if (takeEvents.isEmpty() || _state.value.isRecording) return
        playbackJob = viewModelScope.launch {
            _state.update { it.copy(isPlaying = true, statusMessage = "正在回放") }
            var previousAt = 0L
            takeEvents.sortedBy { it.atMs }.forEach { event ->
                delay((event.atMs - previousAt).coerceAtLeast(0))
                previousAt = event.atMs
                when (event) {
                    is TakeEvent.Note -> {
                        _commands.emit(PerformanceCommand.PlayNote(event.note, event.instrument, _state.value.volume))
                    }
                    is TakeEvent.Drum -> _commands.emit(PerformanceCommand.PlayDrum(event.drumId, _state.value.volume))
                }
            }
            delay(800)
            _state.update { it.copy(isPlaying = false, statusMessage = "回放完成") }
        }
    }

    private fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        _commands.tryEmit(PerformanceCommand.StopAll)
        _state.update { it.copy(isPlaying = false, statusMessage = "回放已停止") }
    }

    private fun exportTake() {
        if (takeEvents.isEmpty()) return
        _commands.tryEmit(PerformanceCommand.SaveTake(takeJson()))
    }

    private fun panic() {
        stopPlayback()
        noteVisualJob?.cancel()
        _commands.tryEmit(PerformanceCommand.StopAll)
        _state.update { it.copy(activeNote = null, statusMessage = "全部声音已停止") }
    }

    private fun record(event: TakeEvent) {
        if (!_state.value.isRecording) return
        takeEvents += event
        _state.update { it.copy(takeCount = takeEvents.size, takeDurationMs = event.atMs) }
    }

    private fun elapsedRecordingTime(): Long = if (_state.value.isRecording) clock() - recordStartedAt else 0L

    private fun takeJson(): String {
        val body = takeEvents.joinToString(separator = ",\n") { event ->
            when (event) {
                is TakeEvent.Note -> "    {\"type\":\"note\",\"note\":${event.note},\"instrument\":\"${event.instrument.name}\",\"atMs\":${event.atMs}}"
                is TakeEvent.Drum -> "    {\"type\":\"drum\",\"drumId\":${event.drumId},\"atMs\":${event.atMs}}"
            }
        }
        return """{
  "format": "pico-native-spatial-midi-take",
  "version": 1,
  "bpm": ${_state.value.bpm},
  "transpose": ${_state.value.transpose},
  "durationMs": ${_state.value.takeDurationMs},
  "events": [
$body
  ]
}
"""
    }

    override fun onCleared() {
        metronomeJob?.cancel()
        playbackJob?.cancel()
        _commands.tryEmit(PerformanceCommand.StopAll)
        super.onCleared()
    }

    class Factory(
        private val repository: PerformanceRepository = DefaultPerformanceRepository(),
        private val resolveMidiNote: ResolveMidiNoteUseCase = ResolveMidiNoteUseCase(),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            StudioViewModel(repository, resolveMidiNote) as T
    }
}
