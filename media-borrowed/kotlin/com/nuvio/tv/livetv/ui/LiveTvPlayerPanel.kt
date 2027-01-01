// Only what YouTube and Music use, taken from NuvioPlusIPTV (GPL-3.0).
package com.nuvio.tv.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nuvio.tv.ui.theme.NuvioTheme

/** The glass behind the bar and the gear panel: the theme's background, see-through. */
@Composable
internal fun glassColor(level: String): Color {
    val base = NuvioTheme.colors.Background
    return base.copy(alpha = when (level) { "solid" -> 0.97f; "darker" -> 0.86f; else -> 0.74f })
}

internal val GLASS_SHAPE = RoundedCornerShape(22.dp)

/** A glass panel: rounded, see-through, with a faint edge (the bar, the gear panel). */
internal fun Modifier.glass(
    color: Color,
    shape: androidx.compose.ui.graphics.Shape = GLASS_SHAPE,
    /** false: same look, but things inside may reach past the edge (the seek picture over the bar). */
    clipContent: Boolean = true,
): Modifier =
    (if (clipContent) this.clip(shape) else this)
        .background(Brush.verticalGradient(listOf(color.copy(alpha = (color.alpha - 0.06f).coerceAtLeast(0f)), color)), shape)
        .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
