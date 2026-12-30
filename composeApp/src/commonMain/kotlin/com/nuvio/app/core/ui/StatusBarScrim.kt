package com.nuvio.app.core.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** Sombra suave arriba de una imagen, para que la hora, la batería y «atrás» se lean sobre fondos claros. */
@Composable
internal fun Modifier.statusBarScrim(): Modifier {
    val density = LocalDensity.current
    val height = WindowInsets.statusBars.getTop(density) + with(density) { 24.dp.toPx() }
    return drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
                startY = 0f,
                endY = height,
            ),
            size = Size(size.width, height),
        )
    }
}
