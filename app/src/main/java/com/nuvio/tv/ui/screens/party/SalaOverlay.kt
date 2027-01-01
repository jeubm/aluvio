@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.party

import com.nuvio.tv.ui.theme.NuvioTheme
import androidx.compose.foundation.border
import com.nuvio.tv.ui.theme.aluvioPanel
import com.nuvio.tv.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.nuvio.tv.core.party.PartyRepository
import com.nuvio.tv.core.party.SALAS_URL
import com.nuvio.tv.core.party.SalaChatMessage
import com.nuvio.tv.core.party.SalaSession
import com.nuvio.tv.core.party.emojiSpans
import com.nuvio.tv.core.party.isOnlyEmoji
import com.nuvio.tv.core.party.parseEmojiMap
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val WHEEL = listOf("❤️", "😂", "😮", "😢", "👍", "🙌")
private val PANEL = Color(0xE6100E18)

private data class Floating(val id: String, val emoji: String, val mine: Boolean)

/** Character to file name, from the Teams emoji inside the APK. */
@Composable
private fun emojiMap(): Map<String, String> {
    val context = LocalContext.current
    val map by produceState(emptyMap<String, String>()) {
        value = withContext(Dispatchers.IO) {
            runCatching { parseEmojiMap(context.assets.open("emoji/map.tsv").bufferedReader().use { it.readText() }) }
                .getOrDefault(emptyMap())
        }
    }
    return map
}

/** The still image from the APK stays until the animated one arrives from the rooms server. */
@Composable
private fun TeamsEmoji(file: String, modifier: Modifier = Modifier) {
    var animated by remember(file) { mutableStateOf(false) }
    val context = LocalContext.current
    val request = remember(file) {
        ImageRequest.Builder(context)
            .data("$SALAS_URL/emoji/$file")
            .httpHeaders(NetworkHeaders.Builder().set("Authorization", SalaSession.authorization).build())
            .build()
    }
    Box(modifier) {
        if (!animated) AsyncImage("file:///android_asset/emoji/$file", contentDescription = null, modifier = Modifier.fillMaxSize())
        AsyncImage(request, contentDescription = null, modifier = Modifier.fillMaxSize(), onSuccess = { animated = true })
    }
}

/** For the screens that have no player of their own to hang the messages on; reaches dialogs too. */
val LocalSalaParty = androidx.compose.runtime.staticCompositionLocalOf<PartyRepository?> { null }

@Composable
internal fun SalaMessages() {
    val repository = LocalSalaParty.current ?: return
    val state by repository.state.collectAsStateWithLifecycle()
    state.party?.let { SalaOverlay(repository, it.memberId, bottomPadding = 40.dp) }
}

/** Live messages as bubbles and emoji reactions floating over the video. */
@Composable
internal fun SalaOverlay(
    repository: PartyRepository,
    myMemberId: String,
    bottomPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val map = emojiMap()
    val bubbles = remember { mutableStateListOf<SalaChatMessage>() }
    val floating = remember { mutableStateListOf<Floating>() }
    // The last messages, so a late reaction can bring its bubble back.
    val seen = remember { LinkedHashMap<String, SalaChatMessage>() }
    LaunchedEffect(repository) {
        launch {
            SalaSession.reactions.collect { (id, reactions) ->
                val message = (seen[id] ?: return@collect).copy(reactions = reactions)
                seen[id] = message
                val shown = bubbles.indexOfFirst { it.id == id }
                if (shown >= 0) {
                    bubbles[shown] = message
                } else if (reactions.isNotEmpty()) {
                    bubbles += message
                    if (bubbles.size > 2) bubbles.removeAt(0)
                    launch {
                        delay(4_000)
                        bubbles.removeAll { it.id == id }
                    }
                }
            }
        }
        repository.messages.collect { message ->
            seen[message.id] = message
            if (seen.size > 20) seen.remove(seen.keys.first())
            val text = message.text.trim()
            if (isOnlyEmoji(text) && stickerOf(text) == null) {
                if (floating.size < 8) floating += Floating(message.id, text, message.memberId == myMemberId)
            } else {
                bubbles += message
                if (bubbles.size > 2) bubbles.removeAt(0)
                launch {
                    delay(6_000)
                    bubbles.removeAll { it.id == message.id }
                }
            }
        }
    }
    val bottom by animateDpAsState(bottomPadding, label = "salaBubblesBottom")
    val asks by repository.asks.collectAsStateWithLifecycle()
    val playbackAsk = asks.playback.lastOrNull()
    val askLine = asks.control.values.lastOrNull()?.let { stringResource(R.string.party_ask_control, it) }
        ?: asks.link?.let { stringResource(R.string.party_ask_link, it) }
        ?: playbackAsk?.let { stringResource(askText(it.command.kind), it.memberName) }
    Box(modifier = modifier.fillMaxSize()) {
        if (askLine != null) {
            Text(
                text = "$askLine · ${stringResource(R.string.party_ask_answer_in_group)}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(32.dp)
                    .aluvioPanel(PANEL, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 32.dp, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            bubbles.forEachIndexed { index, message ->
                val me = repository.state.value.party?.member(myMemberId)?.displayName
                val mentioned = me != null && message.text.contains("@$me", ignoreCase = true)
                key(message.id) { Bubble(message, map, older = index < bubbles.lastIndex, mentioned = mentioned) }
            }
        }
        floating.forEach { reaction ->
            key(reaction.id) { FloatingReaction(reaction, map) { floating.remove(reaction) } }
        }
    }
}

@Composable
private fun Bubble(message: SalaChatMessage, map: Map<String, String>, older: Boolean, mentioned: Boolean) {
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
    val alpha by animateFloatAsState(if (older) 0.55f else 1f, label = "salaBubbleAlpha")
    Row(
        modifier = Modifier
            .graphicsLayer {
                this.alpha = alpha * enter.value.coerceIn(0f, 1f)
                translationY = (1f - enter.value) * 34.dp.toPx()
            }
            .aluvioPanel(PANEL, RoundedCornerShape(24.dp))
            .then(if (mentioned) Modifier.border(2.dp, NuvioTheme.colors.Secondary, RoundedCornerShape(24.dp)) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message.memberName, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.6f))
        val sticker = stickerOf(message.text)
        if (sticker != null) {
            AsyncImage("file:///android_asset/stickers/$sticker.webp", contentDescription = sticker, modifier = Modifier.size(96.dp))
            return@Row
        }
        val spans = remember(message.text, map) { emojiSpans(message.text, map) }
        val text = buildAnnotatedString {
            var from = 0
            spans.forEach { (range, file) ->
                append(message.text.substring(from, range.first))
                appendInlineContent(file, message.text.substring(range.first, range.last + 1))
                from = range.last + 1
            }
            append(message.text.substring(from))
        }
        Text(
            text = text,
            inlineContent = spans.associate { (_, file) ->
                file to InlineTextContent(Placeholder(1.4.em, 1.4.em, PlaceholderVerticalAlign.TextCenter)) {
                    TeamsEmoji(file, Modifier.fillMaxSize())
                }
            },
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 420.dp),
        )
        if (message.reactions.isNotEmpty()) {
            Text(
                text = message.reactions.entries.joinToString(" ") { (emoji, who) -> "$emoji ${who.size}" },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

/** Mine flies out from where the wheel was; the others rise on the right. */
@Composable
private fun FloatingReaction(reaction: Floating, map: Map<String, String>, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(1_900, easing = LinearOutSlowInEasing))
        onDone()
    }
    val file = emojiSpans(reaction.emoji, map).firstOrNull()?.second
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val end = maxWidth - 130.dp
        val start = if (reaction.mine) maxWidth * 0.3f else end
        val value = progress.value
        Box(
            Modifier
                .offset(x = start + (end - start) * value, y = maxHeight - 170.dp - 170.dp * value)
                .graphicsLayer { alpha = minOf(1f, value * 8f, (1f - value) * 3.3f) },
        ) {
            if (file != null) TeamsEmoji(file, Modifier.size(72.dp)) else Text(reaction.emoji, style = MaterialTheme.typography.displayMedium)
        }
    }
}

/** A window of its own, so the remote and Back stay here instead of reaching the player. */
@Composable
internal fun ReactionWheel(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val map = emojiMap()
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        LaunchedEffect(Unit) { first.requestFocusAfterFrames() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Row(
                modifier = Modifier.padding(bottom = 110.dp).aluvioPanel(PANEL, CircleShape).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                WHEEL.forEachIndexed { index, emoji ->
                    val open = remember { Animatable(0f) }
                    LaunchedEffect(Unit) {
                        delay(index * 45L)
                        open.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
                    }
                    IconButton(
                        onClick = { onPick(emoji) },
                        colors = IconButtonDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.White),
                        modifier = Modifier
                            .size(56.dp)
                            .graphicsLayer {
                                scaleX = open.value
                                scaleY = open.value
                                translationY = (1f - open.value) * 46.dp.toPx()
                            }
                            .then(if (index == 0) Modifier.focusRequester(first) else Modifier),
                    ) {
                        val file = map[emoji]
                        if (file != null) TeamsEmoji(file, Modifier.size(40.dp)) else Text(emoji)
                    }
                }
            }
        }
    }
}

private val STICKERS = listOf("hola", "amor", "jaja", "wow", "triste", "palomitas", "pausa", "zzz")

/** The phone sends a drawing as a whole message such as `[sticker:amor]`. */
private fun stickerOf(text: String): String? =
    text.trim().removeSurrounding("[sticker:", "]").takeIf { it != text.trim() && it in STICKERS }
