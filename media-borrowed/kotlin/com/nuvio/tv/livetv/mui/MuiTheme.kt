// Only what YouTube and Music use, taken from NuvioPlusIPTV (GPL-3.0).
package com.nuvio.tv.livetv.mui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.SoundEffectConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request


/*
 * Pieces shared by the Modern screens: the theme hook (AMOLED / Super AMOLED / accent), the
 * focus-move sound, the animated "playing" bars, league colours and logo colours.
 */

/** Only the colours of [MuiTheme] (accent, AMOLED, the theme's background): for screens with a look of their own (Music, NuTube) whose highlights follow the accent. */
@Composable
internal fun MuiSyncColors() {
    val c = NuvioTheme.colors
    val black = Color.Black
    val amoled = c.Background == black
    val deep = amoled && c.BackgroundCard == black
    val accent = c.Secondary
    val onAccent = c.OnSecondary
    remember(amoled, deep, accent, onAccent) { Mui.sync(amoled, deep, accent, onAccent) }
    // Match theme: the Modern background that goes with the app's theme.
    val appTheme = com.nuvio.tv.ui.theme.LocalAppTheme.current
    remember(appTheme, c) {
        Mui.themeBackdrop = when (appTheme) {
            com.nuvio.tv.domain.model.AppTheme.ARCTIC_BLUE, com.nuvio.tv.domain.model.AppTheme.OCEAN -> "arctic"
            com.nuvio.tv.domain.model.AppTheme.ROSE_GOLD, com.nuvio.tv.domain.model.AppTheme.ROSE -> "rose"
            com.nuvio.tv.domain.model.AppTheme.EMERALD, com.nuvio.tv.domain.model.AppTheme.JADE -> "emerald"
            com.nuvio.tv.domain.model.AppTheme.GRAPHITE -> "graphite"
            com.nuvio.tv.domain.model.AppTheme.GOLD, com.nuvio.tv.domain.model.AppTheme.AMBER -> "copper"
            com.nuvio.tv.domain.model.AppTheme.VIOLET -> "original"
            com.nuvio.tv.domain.model.AppTheme.WHITE -> "auto"
            // Crimson, Custom: the theme's own colours, as the classic guide's Match theme does.
            else -> "auto"
        }
    }
}

/**
 * Wraps a Modern screen so its colours follow the app's Appearance settings: AMOLED turns the
 * background pure black, Super AMOLED also darkens the cards, and the accent colour drives the
 * focus ring, selected pills, progress and icons. Reads the real app theme (not the legacy guide's).
 */
@Composable
internal fun MuiTheme(content: @Composable () -> Unit) {
    MuiSyncColors()
    // The app's own font (Settings > Appearance > Fonts): every Text in the redesigned screens and their
    // menus inherits it, instead of the platform default.
    val family = androidx.tv.material3.MaterialTheme.typography.bodyMedium.fontFamily
    androidx.compose.material3.ProvideTextStyle(
        androidx.compose.material3.LocalTextStyle.current.merge(androidx.compose.ui.text.TextStyle(fontFamily = family)),
        content,
    )
}

// ------------------------------------------------------------------ sound

/** Remembers the last D-pad key so the focus that follows it can click in the right direction. */
internal object MuiSound {
    @Volatile private var code: Key? = null
    @Volatile private var at = 0L

    fun note(key: Key) {
        code = key
        at = System.currentTimeMillis()
    }

    /** The system click for the focus move that just happened, or null when no D-pad key caused it. */
    fun take(): Int? {
        if (System.currentTimeMillis() - at > 400L) return null
        at = 0L
        return when (code) {
            Key.DirectionUp -> SoundEffectConstants.NAVIGATION_UP
            Key.DirectionDown -> SoundEffectConstants.NAVIGATION_DOWN
            Key.DirectionLeft -> SoundEffectConstants.NAVIGATION_LEFT
            Key.DirectionRight -> SoundEffectConstants.NAVIGATION_RIGHT
            else -> null
        }
    }
}

/** The same colour a shade lighter. */
internal fun lighter(c: Color, by: Float = 0.24f): Color = androidx.compose.ui.graphics.lerp(c, Color.White, by)

/** A second colour for a card that has only one (a fight card, a tour event): the same colour turned along the wheel. */
internal fun companion(c: Color, degrees: Float = 32f): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[0] = (hsv[0] + degrees) % 360f
    return Color(android.graphics.Color.HSVToColor(hsv))
}
