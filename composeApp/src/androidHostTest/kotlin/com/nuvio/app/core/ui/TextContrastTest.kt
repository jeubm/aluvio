package com.nuvio.app.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertTrue

class TextContrastTest {
    private fun contrast(text: Color, background: Color): Float {
        val a = text.compositeOver(background).luminance() + 0.05f
        val b = background.luminance() + 0.05f
        return maxOf(a, b) / minOf(a, b)
    }

    @Test
    fun grayTextStaysReadableOnEveryTheme() {
        val palettes = AppTheme.entries.map { ThemeColors.getColorPalette(it) }
        for (palette in palettes) {
            val colors = defaultNuvioThemeTokens(palette, amoled = false, colorScheme = null).colors
            for (background in listOf(colors.background, colors.surface, colors.surfaceCard, colors.surfaceGlass.compositeOver(colors.surface))) {
                assertTrue(contrast(colors.textMuted, background) >= 4.5f, "muted on $background")
                assertTrue(contrast(colors.textDisabled, background) >= 3f, "disabled on $background")
            }
        }
    }

    @Test
    fun accentsAndButtonLabelsStayReadable() {
        for (theme in AppTheme.entries.filter { it != AppTheme.CUSTOM }) {
            val palette = ThemeColors.getColorPalette(theme)
            for (background in listOf(palette.background, palette.backgroundElevated, palette.backgroundCard)) {
                assertTrue(contrast(palette.secondary, background) >= 4.5f, "$theme accent on $background")
            }
            assertTrue(contrast(palette.onSecondary, palette.secondary) >= 4.5f, "$theme button label")
            assertTrue(contrast(palette.onSecondaryVariant, palette.secondaryVariant) >= 4.5f, "$theme variant label")
        }
    }
}
