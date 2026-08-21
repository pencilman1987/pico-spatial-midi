package com.haisnap.spatialmidi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.haisnap.spatialmidi.ui.studio.StudioScreen
import com.haisnap.spatialmidi.ui.theme.rememberStudioColorScheme
import kotlinx.coroutines.delay

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            PicoTheme(colorScheme = rememberStudioColorScheme()) {
                var studioReady by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    // Commit a lightweight first frame before loading the full performance surface.
                    // This keeps cold SpatialUI class verification outside the system startup gate.
                    withFrameNanos { }
                    delay(450)
                    studioReady = true
                }
                if (studioReady) {
                    StudioScreen()
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize().background(PicoTheme.colorScheme.fillPrimary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "正在初始化空间乐器…",
                            style = PicoTheme.typography.titleMedium,
                            color = PicoTheme.colorScheme.labelSecondary,
                        )
                    }
                }
            }
        }
    }
