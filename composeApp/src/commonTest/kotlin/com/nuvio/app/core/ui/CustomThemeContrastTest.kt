package com.nuvio.app.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CustomThemeContrastTest {
    @Test
    fun `dark picks are lightened until they read and light ones are left alone`() {
        listOf(0xFF1B4D33, 0xFF000000, 0xFF0000FF, 0xFF4B0082).forEach { value ->
            val color = Color(value).readableOnCard()
            val card = lerp(Color(0xFF20242A), color, 0.06f)
            assertTrue((color.luminance() + 0.05f) / (card.luminance() + 0.05f) >= 4.5f, "$value")
        }
        assertEquals(Color(0xFF4AC48A), Color(0xFF4AC48A).readableOnCard())
    }

    @Test
    fun `grey text reads on the gradient of every theme and of very light picks`() {
        val picks = listOf(0xFAFAFA, 0xFFF596, 0xF4C2D7, 0x000000)
        val palettes = AppTheme.entries.map { it to ThemeColors.getColorPalette(it) } +
            picks.map { AppTheme.CUSTOM to CustomThemeColors.solid(it).toColorPalette() }
        val muted = Color(0xFFA8AEB5).luminance() + 0.05f
        palettes.forEach { (theme, palette) ->
            nuvioAmbientColors(theme, palette, amoled = false, gradientEnabled = true).auras.forEach { aura ->
                val panel = aura.copy(alpha = (aura.alpha * 1.4f).coerceAtMost(1f)).compositeOver(palette.backgroundCard)
                assertTrue(muted / (panel.luminance() + 0.05f) >= 4.3f, "$theme ${palette.secondary}")
            }
        }
    }
}
