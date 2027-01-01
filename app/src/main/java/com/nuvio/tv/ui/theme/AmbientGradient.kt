package com.nuvio.tv.ui.theme

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** Aluvio's background gradient. On until turned off in Appearance. */
internal object AmbientGradient {
    var enabled by mutableStateOf(false)
        private set

    /** Players on screen: the glow is drawn over the page, so it hides while there is video. */
    var videos by mutableStateOf(0)

    private fun store(context: Context) = context.getSharedPreferences("aluvio_look", 0)

    fun load(context: Context) {
        enabled = store(context).getBoolean("gradient", true)
    }

    fun set(context: Context, value: Boolean) {
        enabled = value
        store(context).edit().putBoolean("gradient", value).apply()
    }
}

/**
 * Glows of the theme colour in two corners. Drawn over the screen with Screen blending, so it shows on the dark
 * background without every screen having to paint a see-through one.
 */
internal fun Modifier.ambientGradient(color: Color, visible: Boolean): Modifier =
    if (!visible) this else drawWithContent {
        drawContent()
        val radius = size.width * .65f
        for ((corner, strength) in listOf(Offset.Zero to .34f, Offset(size.width, size.height) to .22f)) {
            drawRect(
                Brush.radialGradient(listOf(color.copy(alpha = strength), Color.Transparent), corner, radius),
                blendMode = BlendMode.Screen,
            )
        }
    }

/** Cards and buttons on a glass panel let it show through; with the gradient off they stay solid. */
internal fun Color.glassy(): Color = if (AmbientGradient.enabled) copy(alpha = alpha * .6f) else this

/**
 * The background of dialogs, menus, side panels and cards, as on the phone: translucent, with the theme colour
 * glowing inside and a light rim. It does not blur what is behind (over video that cannot be read anyway).
 * With the gradient off it is a plain [color] background.
 */
internal fun Modifier.aluvioPanel(color: Color, shape: Shape = RectangleShape): Modifier = composed {
    if (!AmbientGradient.enabled) return@composed background(color, shape)
    val top = NuvioTheme.colors.Secondary.behindText()
    val bottom = NuvioTheme.palette.secondaryVariant.behindText()
    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = Path().apply { addOutline(outline) }
        val radius = size.maxDimension.coerceAtLeast(1f)
        val first = Brush.radialGradient(listOf(top.copy(alpha = .14f), Color.Transparent), Offset.Zero, radius)
        val second = Brush.radialGradient(
            listOf(bottom.copy(alpha = .10f), Color.Transparent), Offset(size.width, size.height * .9f), radius,
        )
        val rim = Brush.verticalGradient(listOf(Color.White.copy(alpha = .28f), Color.White.copy(alpha = .06f)))
        onDrawBehind {
            clipPath(path) {
                drawRect(color.copy(alpha = color.alpha * .86f))
                drawRect(first)
                drawRect(second)
            }
            // A square panel is usually clipped by its parent: a rim there would be cut off at the corners.
            if (shape != RectangleShape) drawPath(path, rim, style = Stroke(1.dp.toPx()))
        }
    }
}

/** A light theme colour would grey out the panel under light text, so only its glow is darkened. */
private fun Color.behindText(): Color {
    val k = (.12f / luminance().coerceAtLeast(.001f)).coerceAtMost(1f)
    return Color(red * k, green * k, blue * k)
}
