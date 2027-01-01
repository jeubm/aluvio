// From NuvioPlusIPTV (GPL-3.0).
package com.nuvio.tv.livetv.ui

import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun TextInputDialog(
    title: String,
    initial: String,
    hint: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    numeric: Boolean = false,
    /** A PIN being checked: the digits are hidden, and a wrong one is cleared for the next try. */
    secret: Boolean = false
) {
    var text by remember { mutableStateOf(initial) }
    val confirm = { val typed = text; if (secret) text = ""; onConfirm(typed) }
    val fieldFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    LiveDialog(onDismiss = onDismiss) {
        LiveText(title, size = 20.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        // The TV keyboard only opens for a box that takes the highlight once the pop-up's own window has
        // it, so wait for that (and go ahead anyway if it is never reported).
        val window = LocalWindowInfo.current
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(Unit) {
            withTimeoutOrNull(1000) { snapshotFlow { window.isWindowFocused }.first { it } }
            delay(80)
            runCatching { fieldFocus.requestFocus() }
            keyboard?.show()
        }
        // Down is aimed at the confirm button: left to the text box it may stay put, and picked by
        // position it lands on Cancel, which sits nearer the middle.
        Box(Modifier.onPreviewKeyEvent { event ->
            val down = event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown
            if (down) runCatching { confirmFocus.requestFocus() }
            // OK on the box brings the keyboard back.
            val ok = event.key == Key.DirectionCenter
            if (ok && event.type == KeyEventType.KeyUp) keyboard?.show()
            down || ok
        }) {
            LiveTextField(value = text, onValueChange = { text = it }, hint = hint, focusRequester = fieldFocus, password = secret, numeric = numeric, onDone = { confirm() })
        }
        Spacer(Modifier.height(16.dp))
        // Cancel is reached from the confirm button only. A TV keyboard closing on Back can throw the
        // highlight from the box onto Cancel, and Down stays there.
        var onButtons by remember { mutableStateOf(false) }
        // Lags one frame behind, so Cancel stays reachable while the highlight is moving onto it.
        var wasOnButtons by remember { mutableStateOf(false) }
        LaunchedEffect(onButtons) { wasOnButtons = onButtons }
        Row(Modifier.onFocusChanged { onButtons = it.hasFocus }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LiveFocusRow(modifier = Modifier.focusRequester(confirmFocus), onClick = { confirm() }) { f -> LiveText(confirmLabel, color = focusedTextColor(f)) }
            LiveFocusRow(modifier = Modifier.focusProperties { canFocus = onButtons || wasOnButtons }, onClick = onDismiss) { f -> LiveText(androidx.compose.ui.res.stringResource(com.nuvio.tv.R.string.action_cancel), color = focusedTextColor(f)) }
        }
    }
}

@Composable
internal fun LiveTextField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    focusRequester: FocusRequester? = null,
    password: Boolean = false,
    numeric: Boolean = false,
    onDone: () -> Unit = {}
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(NuvioTheme.colors.Field)
            .border(2.dp, if (focused) NuvioTheme.colors.FocusRing else Color.Transparent, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) LiveText(hint, color = NuvioTheme.colors.TextTertiary)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = NuvioTheme.colors.TextPrimary, fontSize = 16.sp),
            cursorBrush = SolidColor(NuvioTheme.colors.FocusRing),
            visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation()
            else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Done,
                keyboardType = if (numeric) androidx.compose.ui.text.input.KeyboardType.Number
                else androidx.compose.ui.text.input.KeyboardType.Text
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { focused = it.isFocused }
        )
    }
}
