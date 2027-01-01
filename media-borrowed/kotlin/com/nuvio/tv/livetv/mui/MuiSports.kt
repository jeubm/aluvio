@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

// Only what YouTube and Music use, taken from NuvioPlusIPTV (GPL-3.0).
package com.nuvio.tv.livetv.mui

import com.nuvio.tv.ui.components.NuvioScrollDefaults
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.key
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Like Modern Home, Down advances past a cropped row. Up may land on it
// while more than half of it is still visible.
internal fun sportsHoldTarget(
    direction: Int,
    atBottom: Boolean,
    topOffset: Int,
    topSize: Int,
    firstUnclipped: Int,
    lastVisible: Int,
): Int = when {
    direction > 0 && atBottom -> lastVisible
    direction < 0 && topOffset > -topSize / 2 -> 0
    firstUnclipped >= 0 -> firstUnclipped
    else -> 0
}

@Suppress("DEPRECATION")
private val sportsRowSpring = NuvioScrollDefaults.smoothScrollSpec.scrollAnimationSpec

// A drag skips whole game rows. Only the leading card in each composed row
// is a landing target. Earlier games can still be reached with Left.
internal class SportsLanding(private val scope: kotlinx.coroutines.CoroutineScope) {
    var focusedRow: String? = null
    val targets = mutableMapOf<Any, FocusRequester>()
    val dragging = mutableStateOf(false)

    fun land(state: LazyListState, direction: Int): String? {
        val info = state.layoutInfo
        val visible = info.visibleItemsInfo.filter {
            it.offset + it.size > 0 && it.offset < info.viewportEndOffset && it.key in targets
        }
        if (visible.isEmpty()) return null
        val top = visible.first()
        val target = visible[sportsHoldTarget(
            direction, !state.canScrollForward, top.offset, top.size,
            visible.indexOfFirst { it.offset >= 0 }, visible.lastIndex,
        )]
        for (row in listOf(target) + visible.filterNot { it.index == target.index }) {
            val sameRow = focusedRow == row.key
            if (targets[row.key]?.requestFocus() != true) continue
            // A short hold can end on the very same card. No focus change
            // means no automatic bring-into-view to finish aligning the row.
            if (sameRow && row.offset != 0 && row.size <= info.viewportSize.height) {
                scope.launch {
                    withFrameNanos { }
                    if (!dragging.value && !state.isScrollInProgress && focusedRow == row.key) {
                        val current = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == row.key }
                        if (current != null) state.animateScrollBy(current.offset.toFloat(), sportsRowSpring)
                    }
                }
            }
            return row.key.toString()
        }
        return null
    }
}

internal val LocalSportsLanding = androidx.compose.runtime.staticCompositionLocalOf<SportsLanding?> { null }
