// From NuvioPlusIPTV (GPL-3.0).
@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.nuvio.tv.livetv.mui

import com.nuvio.tv.livetv.modern.ModernPrefs
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.R
import androidx.compose.ui.unit.LayoutDirection

/**
 * Rows of cards that scroll like the rows on Nuvio's Home: the highlighted card stays in the first
 * place, [start] from the row's left edge (the row's own start padding), and the row slides under it.
 * Near the end of a row, where the last cards can't reach the first place, the row simply stops.
 */
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
@Composable
internal fun MuiRowScroll(start: Dp = 28.dp, content: @Composable () -> Unit) {
    val startPx = with(LocalDensity.current) { start.toPx() }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val jump = LocalCardsJump.current
    val spec = remember(startPx, rtl, jump) {
        object : BringIntoViewSpec {
            override val scrollAnimationSpec: AnimationSpec<Float>
                get() = muiScrollSpec(jump)

            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val d = if (rtl) (offset + size) - (containerSize - startPx) else offset - startPx
                // Ignore sub-pixel differences so a card already in place never starts a glide.
                return if (kotlin.math.abs(d) < 1f) 0f else d
            }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

internal fun muiScrollSpec(jump: Boolean = false): AnimationSpec<Float> =
    if (ModernPrefs.animationsOn && !jump) tween(durationMillis = 110, easing = androidx.compose.animation.core.LinearEasing) else snap()

/** True on a page whose cards move in one step instead of sliding (Sports settings, Jump Between Cards). */
internal val LocalCardsJump = androidx.compose.runtime.staticCompositionLocalOf { false }
