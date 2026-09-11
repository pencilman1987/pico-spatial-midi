package com.haisnap.spatialmidi

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haisnap.spatialmidi.ui.StudioApp
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            StudioApp(
                modifier = Modifier.windowConstraints(
                    minWidth = 960.dp,
                    minHeight = 600.dp,
                    minDepth = 420.dp,
                    maxWidth = 1600.dp,
                    maxHeight = 1000.dp,
                    maxDepth = 700.dp,
                ),
            )
        }
    }
