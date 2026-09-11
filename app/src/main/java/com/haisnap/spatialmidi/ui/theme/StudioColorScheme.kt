package com.haisnap.spatialmidi.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.ui.design.ColorScheme
import com.pico.spatial.ui.design.systemColorScheme

@Composable
fun rememberStudioColorScheme(): ColorScheme {
    val base = systemColorScheme(LocalContext.current)
    return base.copy(
        fillPrimary = Color(0xFF0B1024), // design-style: fixed-figma-color Resonance Stage indigo
        fillSecondary = Color(0xFF151B31), // design-style: fixed-figma-color raised indigo
        fillTertiary = Color(0xFF242B3E), // design-style: fixed-figma-color graphite
        fillLight = Color(0xFFF2EEE4), // design-style: fixed-figma-color ivory
        labelPrimaryLight = Color(0xFF0B1024), // design-style: fixed-figma-color dark-on-light
        labelPrimary = Color(0xFFF2EEE4), // design-style: fixed-figma-color primary label
        labelSecondary = Color(0xFFC8C4BA), // design-style: fixed-figma-color secondary label
        labelTertiary = Color(0xFF99958D), // design-style: fixed-figma-color tertiary label
        labelQuaternary = Color(0xFF6E7483), // design-style: fixed-figma-color disabled label
        lightenHover = Color(0xFF343D55), // design-style: fixed-figma-color hover
        lightenPressed = Color(0xFF242B3E), // design-style: fixed-figma-color pressed
        error = Color(0xFFFF796F), // design-style: fixed-figma-color record/coral
        alert = Color(0xFFB98A50), // design-style: fixed-figma-color brass
        passable = Color(0xFF65D6DE), // design-style: fixed-figma-color cyan success
        interaction = Color(0xFF65D6DE), // design-style: fixed-figma-color cyan interaction
        dividerLine = Color(0x33F2EEE4), // design-style: fixed-figma-color divider
    )
}
