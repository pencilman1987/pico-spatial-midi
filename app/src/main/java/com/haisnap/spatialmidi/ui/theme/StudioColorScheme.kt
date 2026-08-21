package com.haisnap.spatialmidi.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import com.haisnap.spatialmidi.R
import com.pico.spatial.ui.design.ColorScheme
import com.pico.spatial.ui.design.systemColorScheme

@Composable
fun rememberStudioColorScheme(): ColorScheme {
    val base = systemColorScheme(LocalContext.current)
    return base.copy(
        fillPrimary = colorResource(R.color.studio_ink),
        fillSecondary = colorResource(R.color.studio_ink_raised),
        fillTertiary = colorResource(R.color.studio_felt),
        fillLight = colorResource(R.color.studio_ivory),
        labelPrimaryLight = colorResource(R.color.studio_ink),
        labelPrimary = colorResource(R.color.studio_ivory),
        labelSecondary = colorResource(R.color.studio_ivory_dim),
        labelTertiary = colorResource(R.color.studio_label_tertiary),
        labelQuaternary = colorResource(R.color.studio_label_quaternary),
        lightenHover = colorResource(R.color.studio_felt_light),
        lightenPressed = colorResource(R.color.studio_felt),
        error = colorResource(R.color.studio_record),
        alert = colorResource(R.color.studio_brass),
        passable = colorResource(R.color.studio_signal),
        interaction = colorResource(R.color.studio_signal),
        dividerLine = colorResource(R.color.studio_divider),
    )
}
