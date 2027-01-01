@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

// Only what YouTube and Music use, taken from NuvioPlusIPTV (GPL-3.0).
package com.nuvio.tv.livetv.mui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R


/**
 * The shared card of the redesign's dialogs (PIN, new group, delete group, record, fix match...): a dim
 * scrim, a rounded card centred on it, a title, a body, and a row of buttons. It holds the focus until it is
 * closed (Back closes it), and the buttons are reached with Left / Right.
 */
@Composable
internal fun MuiDialogFrame(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    width: Dp = 520.dp,
    body: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onClose)
    MuiReturnFocusOnClose()
    MuiScale {
        Box(Modifier.fillMaxSize().background(Mui.Scrim).muiOwnsRemote(onClose), contentAlignment = Alignment.Center) {
            Column(
                modifier.width(width).clip(RoundedCornerShape(22.dp)).background(Mui.Panel)
                    // At the bigger interface sizes a long dialog is taller than the screen.
                    .verticalScroll(rememberScrollState()).padding(28.dp)
                    .focusProperties { exit = { FocusRequester.Cancel } }
                    .focusGroup()
            ) {
                MuiText(title, size = 24, weight = FontWeight.Bold, maxLines = 2)
                if (subtitle != null) MuiText(subtitle, size = 15, color = Mui.Dim, modifier = Modifier.padding(top = 6.dp), maxLines = 3)
                Spacer(Modifier.height(18.dp))
                body()
            }
        }
    }
}

/** The buttons row at the foot of a dialog. */
@Composable
internal fun MuiDialogButtons(content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}

/** A message with a confirm button (red for a destructive one) and Cancel; the focus starts on Cancel, so a stray OK never deletes. */
@Composable
internal fun MuiConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onClose: () -> Unit,
    danger: Boolean = true,
) {
    val cancel = remember { FocusRequester() }
    LaunchedEffect(Unit) { muiTakeFocus(cancel) }
    MuiDialogFrame(title = title, onClose = onClose, subtitle = message) {
        MuiDialogButtons {
            if (danger) MuiPill(confirmLabel, selected = false, off = Color(0xFF7A1F25), onClick = onConfirm)
            else MuiPill(confirmLabel, selected = true, onClick = onConfirm)
            MuiPill(stringResource(R.string.action_cancel), selected = false, requester = cancel, onClick = onClose)
        }
    }
}
