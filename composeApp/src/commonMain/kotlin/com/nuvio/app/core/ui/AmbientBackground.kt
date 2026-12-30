package com.nuvio.app.core.ui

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
): NuvioAmbientColors {
    if (amoled) return NuvioAmbientColors(Color.Black, Color.Black, emptyList())
    val base = palette.background
    val bottom = lerp(palette.background, palette.backgroundElevated, 0.85f)
    if (!gradientEnabled) return NuvioAmbientColors(base, base, emptyList())
    val auras = when (theme) {
        AppTheme.WHITE -> listOf(
            Color(0x696348A0),
            Color(0x625751AE),
            Color(0x3D3CAAB7),
        )
        AppTheme.GRAPHITE -> emptyList()
        else -> {
            val gradient = palette.accentGradient
            if (gradient.size >= 2) {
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
    return NuvioAmbientColors(base, bottom, auras)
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
            listOf(
                aura(auras[0], 0.06f, 0.18f, 0.62f),
                aura(auras[1], 0.95f, 0.72f, 0.58f),
                aura(auras[2], 0.08f, 0.97f, 0.37f),
            )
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
