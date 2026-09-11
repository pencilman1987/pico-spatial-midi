package com.haisnap.spatialmidi.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.haisnap.spatialmidi.ui.studio.StudioScreen
import com.haisnap.spatialmidi.ui.theme.rememberStudioColorScheme
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import kotlinx.coroutines.delay

@Composable
fun StudioApp(modifier: Modifier = Modifier) {
    PicoTheme(colorScheme = rememberStudioColorScheme()) {
        var studioReady by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            delay(450)
            studioReady = true
        }
        Box(modifier = Modifier.fillMaxSize().then(modifier), contentAlignment = Alignment.Center) {
            if (studioReady) {
                StudioScreen()
            } else {
                Text(
                    "正在初始化空间乐器…",
                    style = PicoTheme.typography.titleMedium,
                    color = PicoTheme.colorScheme.labelSecondary,
                )
            }
        }
    }
}
