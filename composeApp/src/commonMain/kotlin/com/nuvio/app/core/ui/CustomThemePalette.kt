package com.nuvio.app.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

fun CustomThemeColors.toColorPalette(): ThemeColorPalette {
    // A very dark pick would hide icons and selected labels, so it is lightened until it reads.
    val picked = colors.map { Color(it or 0xFF000000.toInt()) }
    // The card is tinted with the accent, so every other stop is measured against that card.
    val accent = picked[1].readableOnCard()
    val card = lerp(Color(0xFF20242A), accent, 0.06f)
    val gradient = picked.mapIndexed { index, color -> if (index == 1) accent else color.readableOnCard(card) }
    val focusRing = gradient.maxBy { it.luminance() }
    fun surface(base: Long, tint: Float) = lerp(Color(base), accent, tint)
    fun foreground(color: Color) = if (color.luminance() > 0.179f) Color.Black else Color.White

    return ThemeColorPalette(
        secondary = accent,
        secondaryVariant = gradient[2],
        onSecondary = foreground(accent),
        onSecondaryVariant = foreground(gradient[2]),
        accentGradient = if (isSolid) listOf(accent) else gradient,
        nativeAccentHex = formatHexColor(focusRing.toArgb() and 0xFFFFFF),
        focusRing = focusRing,
        focusBackground = surface(0xFF242424, 0.18f),
        background = surface(0xFF0C0D0F, 0.025f),
        backgroundElevated = surface(0xFF17191D, 0.045f),
        backgroundCard = card,
    )
}

private const val MIN_CONTRAST = 4.5f

private fun contrast(a: Color, b: Color): Float =
    (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)

/** Same hue and saturation, only lighter, until it stands out on [card], or on one tinted with it. */
internal fun Color.readableOnCard(card: Color? = null): Color {
    var result = this
    var lightness = hsl().third
    while (contrast(result, card ?: lerp(Color(0xFF20242A), result, 0.06f)) < MIN_CONTRAST && lightness < 0.95f) {
        lightness += 0.01f
        val (hue, saturation) = hsl()
        result = Color.hsl(hue, saturation, lightness.coerceAtMost(1f))
    }
    return result
}

/** The colour [degrees] away on the wheel; greys stay grey. */
internal fun Color.turned(degrees: Float): Color {
    val (hue, saturation, lightness) = hsl()
    return Color.hsl((hue + degrees + 360f) % 360f, saturation, lightness)
}

private fun Color.hsl(): Triple<Float, Float, Float> {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val delta = max - min
    val lightness = (max + min) / 2f
    if (delta == 0f) return Triple(0f, 0f, lightness)
    val saturation = (delta / (1f - kotlin.math.abs(2f * lightness - 1f))).coerceIn(0f, 1f)
    val sector = when (max) {
        red -> ((green - blue) / delta).mod(6f)
        green -> (blue - red) / delta + 2f
        else -> (red - green) / delta + 4f
    }
    return Triple(sector * 60f, saturation, lightness)
}
