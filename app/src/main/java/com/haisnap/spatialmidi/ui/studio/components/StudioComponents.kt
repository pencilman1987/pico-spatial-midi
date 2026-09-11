package com.haisnap.spatialmidi.ui.studio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haisnap.spatialmidi.domain.model.DrumPad
import com.haisnap.spatialmidi.ui.studio.StudioEvent
import com.haisnap.spatialmidi.ui.studio.StudioUiState
import com.haisnap.spatialmidi.ui.studio.scene.ResonanceKeyboardScene
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Slider
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.windows.AlertDialog
import com.pico.spatial.ui.design.windows.Sheet
import com.pico.spatial.ui.foundation.layout.depth

@Composable
fun StudioContent(
    state: StudioUiState,
    onEvent: (StudioEvent) -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        StudioPanel(
            modifier = Modifier.fillMaxSize(),
            contentPadding = 16,
        ) {
            StudioHeader(state, onEvent)
            Spacer(Modifier.height(12.dp))
            ControlDeck(state, onEvent)
            Spacer(Modifier.height(12.dp))
            PianoSection(state, onEvent, Modifier.weight(1f))
            Spacer(Modifier.height(12.dp))
            LowerDeck(state, onEvent, Modifier.height(224.dp))
        }

    }

    if (state.helpVisible) {
        HelpSheet(onClose = { onEvent(StudioEvent.ToggleHelp) })
    }

    if (state.overwriteDialogVisible) {
        NewRecordingDialog(
            onConfirm = { onEvent(StudioEvent.ConfirmNewRecording) },
            onDismiss = { onEvent(StudioEvent.DismissOverwriteDialog) },
        )
    }
}

@Composable
private fun StudioHeader(state: StudioUiState, onEvent: (StudioEvent) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(PicoTheme.colorScheme.fillTertiary)
                .border(1.dp, PicoTheme.colorScheme.alert, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("▥", style = PicoTheme.typography.headlineMedium, color = PicoTheme.colorScheme.alert)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text("PICO SHARED SPACE INSTRUMENT", style = PicoTheme.typography.labelSmall, color = PicoTheme.colorScheme.alert)
            Text("共振琴场 3D 实机版", style = PicoTheme.typography.headlineMedium, color = PicoTheme.colorScheme.labelPrimary)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                state.statusMessage,
                style = PicoTheme.typography.labelLarge,
                color = PicoTheme.colorScheme.labelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("Shared Space · Volumetric · 3D Build 1.1.2", style = PicoTheme.typography.labelSmall, color = PicoTheme.colorScheme.labelTertiary)
        }
        Button(onClick = { onEvent(StudioEvent.Panic) }) {
            Text("停止全部", color = PicoTheme.colorScheme.labelPrimary)
        }
        Button(onClick = { onEvent(StudioEvent.ToggleHelp) }) {
            Text("帮助", color = PicoTheme.colorScheme.labelPrimary)
        }
    }
}

@Composable
private fun ControlDeck(state: StudioUiState, onEvent: (StudioEvent) -> Unit) {
    StudioPanel(modifier = Modifier.fillMaxWidth().height(112.dp), contentPadding = 14) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlCell("音色", Modifier.weight(1.35f)) {
                Button(onClick = { onEvent(StudioEvent.NextInstrument) }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "${state.selectedInstrument?.name ?: "—"} · ${state.selectedInstrument?.family ?: "—"}",
                        color = PicoTheme.colorScheme.labelPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            ControlCell("主音量 · ${(state.volume * 100).toInt()}%", Modifier.weight(1f)) {
                Slider(
                    value = state.volume,
                    onValueChange = { onEvent(StudioEvent.SetVolume(it)) },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            ControlCell("节拍速度 · ${state.bpm} BPM", Modifier.weight(1.15f)) {
                Slider(
                    value = state.bpm.toFloat(),
                    onValueChange = { onEvent(StudioEvent.SetBpm(it.toInt())) },
                    valueRange = 40f..220f,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            ControlCell("移调", Modifier.weight(0.95f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { onEvent(StudioEvent.ChangeOctave(-1)) }) {
                        Text("−", color = PicoTheme.colorScheme.labelPrimary)
                    }
                    Text(
                        state.transposeLabel,
                        style = PicoTheme.typography.labelLarge,
                        color = PicoTheme.colorScheme.labelPrimary,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = { onEvent(StudioEvent.ChangeOctave(1)) }) {
                        Text("+", color = PicoTheme.colorScheme.labelPrimary)
                    }
                }
            }
            ControlCell("节拍器", Modifier.weight(0.9f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(4) { beat ->
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.currentBeat == beat) PicoTheme.colorScheme.alert
                                        else PicoTheme.colorScheme.labelQuaternary,
                                    ),
                            )
                        }
                    }
                    Button(
                        onClick = { onEvent(StudioEvent.ToggleMetronome) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.isMetronomeOn) PicoTheme.colorScheme.interaction else PicoTheme.colorScheme.fillTertiary,
                            contentColor = PicoTheme.colorScheme.labelPrimary,
                        ),
                    ) {
                        Text(
                            if (state.isMetronomeOn) "停止" else "启动",
                            color = PicoTheme.colorScheme.labelPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlCell(label: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = modifier.fillMaxHeight(), verticalArrangement = Arrangement.Center) {
        Text(label, style = PicoTheme.typography.labelSmall, color = PicoTheme.colorScheme.labelSecondary)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun PianoSection(state: StudioUiState, onEvent: (StudioEvent) -> Unit, modifier: Modifier = Modifier) {
    StudioPanel(modifier = modifier.fillMaxWidth(), contentPadding = 14) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("RESONANCE STAGE · 3D PERFORMANCE FIELD", style = PicoTheme.typography.labelSmall, color = PicoTheme.colorScheme.alert)
                Text("三维主键盘", style = PicoTheme.typography.titleLarge, color = PicoTheme.colorScheme.labelPrimary)
            }
            Text("音高 → X · 力度 → Y · 时间 → −Z", style = PicoTheme.typography.labelSmall, color = PicoTheme.colorScheme.labelSecondary)
        }
        Spacer(Modifier.height(6.dp))
        val context = LocalContext.current
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val fitScale = (maxWidth.value / 1180f).coerceIn(0.72f, 1.14f)
            ResonanceKeyboardScene(
                state = state,
                onEvent = onEvent,
                fitScale = fitScale,
                context = context,
                modifier = Modifier.fillMaxSize().depth(520.dp),
            )
        }
    }
}

@Composable
private fun LowerDeck(state: StudioUiState, onEvent: (StudioEvent) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        DrumBank(state.drums, onEvent, Modifier.weight(1.85f).fillMaxHeight())
        Transport(state, onEvent, Modifier.weight(0.95f).fillMaxHeight())
    }
}

@Composable
private fun DrumBank(drums: List<DrumPad>, onEvent: (StudioEvent) -> Unit, modifier: Modifier = Modifier) {
    StudioPanel(modifier, contentPadding = 14) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("RHYTHM BANK · 1–8", style = PicoTheme.typography.labelSmall, color = PicoTheme.colorScheme.alert)
                Text("鼓垫", style = PicoTheme.typography.titleLarge, color = PicoTheme.colorScheme.labelPrimary)
            }
            Text("离线合成", style = PicoTheme.typography.labelSmall, color = PicoTheme.colorScheme.labelTertiary)
        }
        Spacer(Modifier.height(10.dp))
        drums.chunked(4).forEachIndexed { index, row ->
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { drum ->
                    Button(
                        onClick = { onEvent(StudioEvent.TriggerDrum(drum.id)) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        colors = ButtonDefaults.buttonColors(containerColor = PicoTheme.colorScheme.fillTertiary),
                    ) {
                        Column(horizontalAlignment = Alignment.Start) {
                            Text(drum.label, style = PicoTheme.typography.titleSmall, color = PicoTheme.colorScheme.labelPrimary)
                            Text(drum.name, style = PicoTheme.typography.labelSmall, color = PicoTheme.colorScheme.labelSecondary)
                        }
                    }
                }
            }
            if (index < drums.chunked(4).lastIndex) Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Transport(state: StudioUiState, onEvent: (StudioEvent) -> Unit, modifier: Modifier = Modifier) {
    StudioPanel(modifier, contentPadding = 14) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("LOCAL TAKE RECORDER", style = PicoTheme.typography.labelSmall, color = PicoTheme.colorScheme.alert)
                Text("录音台", style = PicoTheme.typography.titleLarge, color = PicoTheme.colorScheme.labelPrimary)
            }
            Text(
                when {
                    state.isRecording -> "REC"
                    state.takeReady -> "TAKE 01"
                    else -> "EMPTY"
                },
                style = PicoTheme.typography.labelLarge,
                color = if (state.isRecording) PicoTheme.colorScheme.error else PicoTheme.colorScheme.labelSecondary,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("时长", if (state.takeDurationMs == 0L) "—" else "%.1f s".format(state.takeDurationMs / 1000f))
            Stat("事件", state.takeCount.toString())
            Stat("速度", state.bpm.toString())
        }
        Spacer(Modifier.weight(1f))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onEvent(StudioEvent.ToggleRecording) },
                modifier = Modifier.weight(1.35f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isRecording) PicoTheme.colorScheme.error else PicoTheme.colorScheme.fillTertiary,
                ),
            ) {
                Text(
                    if (state.isRecording) "停止录音" else "开始录音",
                    color = PicoTheme.colorScheme.labelPrimary,
                )
            }
            Button(onClick = { onEvent(StudioEvent.TogglePlayback) }, enabled = state.takeReady, modifier = Modifier.weight(1f)) {
                Text(
                    if (state.isPlaying) "停止" else "回放",
                    color = if (state.takeReady) PicoTheme.colorScheme.labelPrimary else PicoTheme.colorScheme.labelQuaternary,
                )
            }
            Button(onClick = { onEvent(StudioEvent.ExportTake) }, enabled = state.takeReady) {
                Text(
                    "保存",
                    color = if (state.takeReady) PicoTheme.colorScheme.labelPrimary else PicoTheme.colorScheme.labelQuaternary,
                )
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, style = PicoTheme.typography.labelSmall, color = PicoTheme.colorScheme.labelTertiary)
        Text(value, style = PicoTheme.typography.titleMedium, color = PicoTheme.colorScheme.labelPrimary)
    }
}

@Composable
private fun HelpSheet(onClose: () -> Unit) {
    Sheet(
        onDismissRequest = onClose,
        title = {
            Text("如何演奏共振琴场", style = PicoTheme.typography.titleLarge, color = PicoTheme.colorScheme.labelPrimary)
        },
        bottom = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(onClick = onClose) { Text("知道了", color = PicoTheme.colorScheme.labelPrimary) }
            }
        },
    ) {
        Text(
            "1 · 指向三维琴键并按住：琴键下沉，声音持续；松开后进入释放尾音。",
            style = PicoTheme.typography.bodyMedium,
            color = PicoTheme.colorScheme.labelSecondary,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "2 · 音符轨迹向空间深处延伸：左右代表音高，高度代表力度，深度代表时间。",
            style = PicoTheme.typography.bodyMedium,
            color = PicoTheme.colorScheme.labelSecondary,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "3 · 鼓垫、节拍器、录音与 JSON 导出均在设备本地完成；异常时可点“停止全部”。",
            style = PicoTheme.typography.bodyMedium,
            color = PicoTheme.colorScheme.labelSecondary,
        )
    }
}

@Composable
private fun NewRecordingDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("开始新的录音？", style = PicoTheme.typography.titleLarge, color = PicoTheme.colorScheme.labelPrimary)
        },
        content = {
            Text("当前 Take 将被新的录音替换。建议先保存 JSON。", color = PicoTheme.colorScheme.labelSecondary)
        },
        buttons = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(onClick = onDismiss) { Text("取消", color = PicoTheme.colorScheme.labelPrimary) }
                Spacer(Modifier.size(8.dp))
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(containerColor = PicoTheme.colorScheme.error),
                ) {
                    Text("替换并录音", color = PicoTheme.colorScheme.labelPrimary)
                }
            }
        },
    )
}

@Composable
private fun StudioPanel(
    modifier: Modifier = Modifier,
    contentPadding: Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(PicoTheme.colorScheme.fillPrimary)
            .border(1.dp, PicoTheme.colorScheme.dividerLine, shape)
            .padding(contentPadding.dp),
        content = content,
    )
}
