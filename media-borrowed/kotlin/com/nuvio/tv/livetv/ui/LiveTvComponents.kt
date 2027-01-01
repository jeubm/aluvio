// Only what YouTube and Music use, taken from NuvioPlusIPTV (GPL-3.0).
package com.nuvio.tv.livetv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.geometry.Offset
import com.nuvio.tv.ui.theme.NuvioTheme

private val TEXT_OVER_PICTURE = androidx.compose.ui.graphics.Shadow(
    color = Color.Black.copy(alpha = 0.55f),
    offset = androidx.compose.ui.geometry.Offset(0f, 1.5f),
    blurRadius = 4f
)

/** A guide title should go still once the viewer has had a chance to read it. */
internal val LocalRepeatLiveTextMarquee = staticCompositionLocalOf { true }

/**
 * @param marquee scrolls single-line text that doesn't fit, like TiviMate does for the
 * focused program. Only turn it on for the focused item.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LiveText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = NuvioTheme.colors.TextPrimary,
    size: TextUnit = 16.sp,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
    align: TextAlign? = null,
    marquee: Boolean = false,
    /** A soft dark shadow, for text over the picture (the info panel). */
    shadow: Boolean = false,
    lineHeight: TextUnit = TextUnit.Unspecified,
    /** The start of the line in a style of its own (the show's title on the play bar), before [text]. */
    lead: String = "",
    leadStyle: androidx.compose.ui.text.SpanStyle = androidx.compose.ui.text.SpanStyle(),
    /** A single line too long for its room is cut in the middle, so "… 1" and "… 2" stay apart. */
    keepEnd: Boolean = false
) {
    val scroll = marquee && maxLines == 1
    val middle = keepEnd && maxLines == 1 && !scroll
    val repeat = scroll && LocalRepeatLiveTextMarquee.current
    // A different title starts a fresh pass even if it measures to the same width.
    key(if (scroll && !repeat) lead + text else null) {
        Text(
            style = if (shadow) androidx.compose.material3.LocalTextStyle.current.copy(shadow = TEXT_OVER_PICTURE) else androidx.compose.material3.LocalTextStyle.current,
            text = remember(lead, leadStyle, text) {
                androidx.compose.ui.text.buildAnnotatedString {
                    if (lead.isNotEmpty()) { pushStyle(leadStyle); append(lead); pop() }
                    append(text)
                }
            },
            modifier = if (scroll && !repeat) {
                modifier.revealGuideTitle()
            } else if (scroll) {
                modifier.basicMarquee(
                    iterations = Int.MAX_VALUE,
                    initialDelayMillis = 1_200,
                    repeatDelayMillis = 1_500
                )
            } else modifier,
            color = color,
            fontSize = size,
            fontWeight = weight,
            maxLines = maxLines,
            softWrap = !scroll && !middle,
            overflow = if (scroll) TextOverflow.Clip else if (middle) TextOverflow.MiddleEllipsis else TextOverflow.Ellipsis,
            textAlign = align,
            lineHeight = lineHeight
        )
    }
}

/** A focusable row that highlights like TiviMate menus. Supports long press. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LiveFocusRow(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onFocused: (() -> Unit)? = null,
    horizontalPadding: Dp = 14.dp,
    verticalPadding: Dp = 10.dp,
    content: @Composable RowScope.(focused: Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    // Selected = solid theme-colour fill (callers draw OnSecondary text on it when not focused).
    Row(
        modifier = modifier
            .muiRowFocus(focused, RoundedCornerShape(12.dp), if (selected) NuvioTheme.colors.Secondary else Color.Transparent)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        content(focused)
    }
}

@Composable
internal fun focusedTextColor(focused: Boolean): Color = NuvioTheme.colors.TextPrimary

/** The red of the LIVE tag (the same everywhere, whatever the theme). */
internal val LIVE_RED = Color(0xFFE53935)

/**
 * The Modern Interface's pop-up colour (its side panels and dialogs), a touch see-through over video at the
 * play bar's lighter darkness levels ("standard" = Lightest, "darker" = Standard, "solid" = Darkest).
 */
internal fun muiSheetColor(level: String): Color =
    com.nuvio.tv.livetv.mui.Mui.Panel.copy(alpha = when (level) { "solid" -> 1f; "darker" -> 0.96f; else -> 0.88f })

/**
 * The Modern Interface's highlight for a menu line or tile: a lighter fill and the accent ring where the remote is
 * (outline = the remote's focus); [idle] is drawn otherwise (the theme colour for a picked line).
 */
internal fun Modifier.muiRowFocus(focused: Boolean, shape: androidx.compose.ui.graphics.Shape, idle: Color = Color.Transparent): Modifier =
    this.clip(shape)
        .background(if (focused) com.nuvio.tv.livetv.mui.Mui.Focus else idle, shape)
        .border(2.dp, if (focused) com.nuvio.tv.livetv.mui.Mui.accent else Color.Transparent, shape)

/**
 * How dark [LiveDialog] panels are ("standard", "darker" or "solid", as [glassColor] takes them).
 * The player sets it to the play bar's darkness, so menus over the video match the bar.
 */
internal val LocalLiveDialogGlass = androidx.compose.runtime.staticCompositionLocalOf { "darker" }

/** Centered modal panel used by the context menu, program info and text input dialogs. */
@Composable
internal fun LiveDialog(
    onDismiss: () -> Unit,
    width: Dp = 520.dp,
    /**
     * A flyout instead of a centered panel: opens just above this spot (a button's bounds in the window),
     * with its left edge on the button's left edge. [minWidth], [corner] and [pad] size the smaller panel.
     */
    anchor: androidx.compose.ui.geometry.Rect? = null,
    minWidth: Dp = 320.dp,
    corner: Dp = 20.dp,
    pad: Dp = 24.dp,
    content: @Composable () -> Unit
) {
    // A dialog opened by a long press appears while OK is still held. Swallow the rest of that
    // press (its repeats and its release) so it can't click the first menu item and close the menu.
    var sawKeyDown by remember { mutableStateOf(false) }
    val openedAt = remember { android.os.SystemClock.uptimeMillis() }
    val glassLevel = LocalLiveDialogGlass.current
    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .onPreviewKeyEvent { e ->
                    val k = e.nativeKeyEvent.keyCode
                    val okKey = k == android.view.KeyEvent.KEYCODE_DPAD_CENTER || k == android.view.KeyEvent.KEYCODE_ENTER ||
                        k == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER || k == android.view.KeyEvent.KEYCODE_BUTTON_A
                    // Some remotes start a fresh "press" in the new window while the button is still
                    // held: any OK in the first moments is the same long press, never a new click.
                    val justOpened = okKey && android.os.SystemClock.uptimeMillis() - openedAt < 900
                    when (e.type) {
                        KeyEventType.KeyDown -> {
                            if (justOpened || (okKey && !sawKeyDown && e.nativeKeyEvent.repeatCount > 0)) {
                                true
                            } else {
                                sawKeyDown = true
                                false
                            }
                        }
                        KeyEventType.KeyUp -> justOpened || !sawKeyDown
                        else -> false
                    }
                }
                .widthIn(min = minWidth, max = width)
                .heightIn(max = 620.dp)
                // The Modern Interface's card (as its side panels and dialogs), as dark as the play bar over video.
                .clip(RoundedCornerShape(corner))
                .background(muiSheetColor(glassLevel))
                .padding(pad)
        ) {
            content()
        }
    }
    // Settings › Live TV › Look › Interface size: every pop-up grows and shrinks with it, like the Modern pages
    // (one opened from a Modern page already has that page's size).
    val scaled: @Composable () -> Unit = { LiveInterfaceSize(body) }
    if (anchor == null) {
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) { scaled() }
    } else {
        val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.roundToPx() }
        androidx.compose.ui.window.Popup(
            popupPositionProvider = remember(anchor, gap) { AboveAnchor(anchor, gap) },
            onDismissRequest = onDismiss,
            properties = androidx.compose.ui.window.PopupProperties(focusable = true)
        ) { scaled() }
    }
}

/** Puts a popup's bottom-left corner just above [anchor] (bounds in the window), kept on screen. */
private class AboveAnchor(private val anchor: androidx.compose.ui.geometry.Rect, private val gapPx: Int) :
    androidx.compose.ui.window.PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: androidx.compose.ui.unit.IntRect,
        windowSize: androidx.compose.ui.unit.IntSize,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        popupContentSize: androidx.compose.ui.unit.IntSize
    ): androidx.compose.ui.unit.IntOffset {
        val x = anchor.left.toInt().coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val y = (anchor.top.toInt() - gapPx - popupContentSize.height).coerceAtLeast(0)
        return androidx.compose.ui.unit.IntOffset(x, y)
    }
}

/**
 * Settings › Live TV › Look › Interface size for the pop-ups and panels over the player: they grow and shrink
 * with it like the Modern pages. Inside a Modern page (already sized by it) nothing changes.
 */
@Composable
internal fun LiveInterfaceSize(content: @Composable () -> Unit) {
    if (com.nuvio.tv.livetv.mui.LocalMuiScaled.current) { content(); return }
    val d = androidx.compose.ui.platform.LocalDensity.current
    val k = com.nuvio.tv.livetv.modern.ModernPrefs.sizeFactor
    if (k == 1f) { content(); return }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * k, d.fontScale)
    ) { content() }
}
