@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

// Only what YouTube and Music use, taken from NuvioPlusIPTV (GPL-3.0).
package com.nuvio.tv.livetv.mui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp


/**
 * The shell of a Mui settings panel: a drawer on the right with a title, a close button and a scrolling body. It holds
 * the focus until it is closed and closes with Back.
 */
@Composable
internal fun MuiSidePanel(
    title: String,
    onClose: () -> Unit,
    subtitle: String? = null,
    width: Dp = 560.dp,
    /** False: the body is not scrolled by the panel (it brings its own lazy list, given the room left). */
    scroll: Boolean = true,
    /** False while a menu opened from inside the panel is showing, so the highlight can move into that menu. */
    holdFocus: Boolean = true,
    body: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onClose)
    MuiReturnFocusOnClose()
    MuiScale {
        Box(Modifier.fillMaxSize().background(Mui.Scrim).muiOwnsRemote(onClose)) {
            Column(
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(width).background(Mui.Panel)
                    .padding(horizontal = 22.dp, vertical = 28.dp)
                    .focusProperties { exit = { if (holdFocus) FocusRequester.Cancel else FocusRequester.Default } }
                    .focusGroup()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
                    Column(Modifier.weight(1f)) {
                        MuiText(title, size = 22, weight = FontWeight.SemiBold)
                        if (subtitle != null) MuiText(subtitle, size = 16, color = Mui.Dim, modifier = Modifier.padding(top = 2.dp))
                    }
                    MuiFocusBox(Modifier.size(46.dp), shape = CircleShape, scale = 1f, onClick = onClose) { _ ->
                        Box(Modifier.fillMaxSize().clip(CircleShape).background(Mui.Raised), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Close, null, tint = Mui.Text, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (scroll) Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    // Room for the top row's focus ring, which is drawn outside its tile and would be cut by the top of the scroller.
                    Spacer(Modifier.height(6.dp))
                    body()
                } else Column(Modifier.fillMaxWidth().weight(1f)) { body() }
            }
        }
    }
}
