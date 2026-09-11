package com.haisnap.spatialmidi.ui.studio

import android.os.Environment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haisnap.spatialmidi.audio.NativeSynthEngine
import com.haisnap.spatialmidi.ui.studio.components.StudioContent
import java.io.File

@Composable
fun StudioScreen(viewModel: StudioViewModel = viewModel(factory = StudioViewModel.Factory())) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val synth = remember(context) {
        NativeSynthEngine(context.applicationContext) { message ->
            viewModel.onEvent(StudioEvent.AudioError(message))
        }
    }

    LaunchedEffect(viewModel, synth) {
        viewModel.commands.collect { command ->
            when (command) {
                is PerformanceCommand.PlayNote -> {
                    synth.playNote(command.note, command.instrument, command.volume)
                }
                is PerformanceCommand.NoteOn -> {
                    synth.noteOn(command.token, command.note, command.instrument, command.volume)
                }
                is PerformanceCommand.NoteOff -> synth.noteOff(command.token)
                is PerformanceCommand.PlayDrum -> synth.playDrum(command.drumId, command.volume)
                is PerformanceCommand.PlayMetronome -> synth.playMetronome(command.accent, command.volume)
                PerformanceCommand.StopAll -> synth.allNotesOff()
                is PerformanceCommand.SaveTake -> {
                    val directory = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
                    val output = File(directory, "spatial-midi-take-${System.currentTimeMillis()}.json")
                    output.writeText(command.json)
                    viewModel.onEvent(StudioEvent.ExportCompleted(output.absolutePath))
                }
            }
        }
    }

    DisposableEffect(synth) {
        onDispose { synth.close() }
    }

    StudioContent(state = state, onEvent = viewModel::onEvent)
}
