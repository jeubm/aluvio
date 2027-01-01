package com.nuvio.app.core.ui

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.graphics.lerp

internal data class NuvioAmbientColors(
    val base: Color,
    val bottom: Color,
    val auras: List<Color>,
    val look: com.aluvio.GradientLook = com.aluvio.GradientLook(),
)

internal val LocalNuvioAmbientColors = staticCompositionLocalOf {
    NuvioAmbientColors(Color(0xFF0D0D0D), Color(0xFF1A1A1A), emptyList())
}

internal val LocalNuvioGradientBackgroundEnabled = staticCompositionLocalOf { true }

internal fun nuvioAmbientColors(
    theme: AppTheme,
    palette: ThemeColorPalette,
    amoled: Boolean,
    gradientEnabled: Boolean,
    look: com.aluvio.GradientLook = com.aluvio.GradientLook(),
): NuvioAmbientColors {
    if (amoled) return NuvioAmbientColors(Color.Black, Color.Black, emptyList())
    val base = palette.background
    val bottom = lerp(palette.background, palette.backgroundElevated, 0.85f)
    if (!gradientEnabled) return NuvioAmbientColors(base, base, emptyList())
    val auras = when (theme) {
        AppTheme.WHITE -> listOf(
            palette.secondary.copy(alpha = 0.30f),
            palette.secondary.copy(alpha = 0.24f),
            palette.secondary.copy(alpha = 0.14f),
        )
        AppTheme.GRAPHITE -> emptyList()
        else -> {
            val gradient = palette.accentGradient
            if (theme == AppTheme.CUSTOM && gradient.size < 2) {
                // One picked colour: two neighbouring tones give the background a real gradient.
                listOf(
                    palette.secondary.copy(alpha = 0.34f),
                    palette.secondary.turned(80f).copy(alpha = 0.30f),
                    palette.secondary.turned(-60f).copy(alpha = 0.18f),
                )
            } else if (gradient.size >= 2) {
                listOf(
                    gradient.first().copy(alpha = 0.22f),
                    gradient[gradient.size / 2].copy(alpha = 0.18f),
                    gradient.last().copy(alpha = 0.10f),
                )
            } else {
                listOf(
                    palette.secondary.copy(alpha = 0.22f),
                    palette.secondaryVariant.copy(alpha = 0.18f),
                    palette.focusRing.copy(alpha = 0.10f),
                )
            }
        }
    }
    // Dimmed after strengthening, so the strongest pick still leaves text readable.
    val picked = auras.map { it.copy(alpha = (it.alpha * look.factor).coerceAtMost(1f)).dimmedBehindText(palette.backgroundCard) }
    return NuvioAmbientColors(base, bottom, picked, look)
}

/** Panels paint the auras this much stronger than the screen does. */
private const val PANEL_AURA_BOOST = 1.4f

/** Where the muted grey text still has a 4.5 contrast. */
private const val MAX_BEHIND_TEXT_LUMINANCE = 0.054f

/** A light pick would grey out the background under light text, so only its gradient is darkened. */
private fun Color.dimmedBehindText(card: Color): Color {
    var result = this
    val panelAlpha = (alpha * PANEL_AURA_BOOST).coerceAtMost(1f)
    while (result.copy(alpha = panelAlpha).compositeOver(card).luminance() > MAX_BEHIND_TEXT_LUMINANCE) {
        result = result.copy(red = result.red * 0.95f, green = result.green * 0.95f, blue = result.blue * 0.95f)
    }
    return result
}

@Composable
internal fun Modifier.nuvioAmbientBackground(): Modifier {
    val ambient = LocalNuvioAmbientColors.current
    val gradientEnabled = LocalNuvioGradientBackgroundEnabled.current
    // Drawn across the whole window, so a header or panel continues the screen behind it.
    var origin by remember { mutableStateOf(Offset.Zero) }
    var window by remember { mutableStateOf(IntSize.Zero) }
    return onGloballyPositioned {
        origin = it.positionInRoot()
        window = it.findRootCoordinates().size
    }.drawWithCache {
        val full = if (window == IntSize.Zero) size else window.toSize()
        val vertical = Brush.verticalGradient(listOf(ambient.base, ambient.bottom), endY = full.height)
        val span = full.maxDimension.coerceAtLeast(1f)
        fun aura(color: Color, x: Float, y: Float, radius: Float) = Brush.radialGradient(
            colors = listOf(color, Color.Transparent),
            center = Offset(full.width * x, full.height * y),
            radius = (span * radius).coerceAtLeast(1f),
        )
        val brushes = ambient.auras.takeIf { gradientEnabled && it.size >= 3 }?.let { auras ->
            val spots = ambient.look.spots
            listOf(0.62f, 0.58f, 0.37f).mapIndexed { i, radius -> aura(auras[i], spots[i].first, spots[i].second, radius) }
        }
        onDrawBehind {
            if (!gradientEnabled) {
                drawRect(ambient.base)
            } else {
                clipRect {
                    translate(-origin.x, -origin.y) {
                        drawRect(vertical, size = full)
                        brushes?.forEach { drawRect(it, size = full) }
                    }
                }
            }
        }
    }
}

/** The theme's gradient inside a dialog, sheet or menu; only [fill] when the gradient is off. */
@Composable
internal fun Modifier.nuvioPanelBackground(fill: Color): Modifier {
    val ambient = LocalNuvioAmbientColors.current
    val auras = ambient.auras
    if (!LocalNuvioGradientBackgroundEnabled.current || auras.size < 3) return background(fill)
    return background(fill).drawBehind {
        val radius = size.maxDimension.coerceAtLeast(1f)
        fun aura(color: Color, center: Offset) = drawRect(
            Brush.radialGradient(
                listOf(color.copy(alpha = (color.alpha * PANEL_AURA_BOOST).coerceAtMost(1f)), Color.Transparent),
                center = center,
                radius = radius,
            ),
        )
        aura(auras[0], Offset.Zero)
        aura(auras[1], Offset(size.width, size.height * 0.9f))
    }
}

/** [nuvioPanelBackground] cut to the panel's shape, for panels whose own colour is transparent. */
@Composable
internal fun Modifier.nuvioPanel(shape: Shape, fill: Color): Modifier = clip(shape).nuvioPanelBackground(fill)
