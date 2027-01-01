package com.nuvio.app.features.party.salas

import androidx.compose.material3.Button
import com.nuvio.app.features.party.PartyAvatar
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.FilledTonalButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioInputField
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random

private val QUICK_REACTIONS = listOf("👍", "❤️", "😂", "😮", "😢", "🔥")
private val QUICK_EMOJI = listOf("😀", "😂", "🥰", "😍", "😎", "😭", "😱", "🤔", "👍", "👏", "🙌", "❤️", "🔥", "🎉", "🍿", "😴")

internal data class SalaMentionQuery(val start: Int, val query: String)

/** The `@...` being typed at the end of the box, if any. */
internal fun mentionQuery(text: String): SalaMentionQuery? {
    val at = text.lastIndexOf('@')
    if (at < 0 || (at > 0 && text[at - 1].isLetterOrDigit())) return null
    val query = text.substring(at + 1)
    if (query.length > 40 || query.any { it == '@' || it == '\n' || it == '\r' } || query.lastOrNull()?.isWhitespace() == true) {
        return null
    }
    return SalaMentionQuery(at, query)
}

/** Ranges of `@Name` in the text that match a room member, longest names first. */
internal fun mentionRanges(text: String, members: List<SalaMember>, myId: String?): List<SalaMention> {
    val named = members
        .mapNotNull { member -> member.name.trim().takeIf { it.isNotEmpty() }?.let { it to member.id } }
        .sortedByDescending { it.first.length }
    if (named.isEmpty()) return emptyList()
    val result = mutableListOf<SalaMention>()
    var i = 0
    while (i < text.length) {
        if (text[i] == '@' && (i == 0 || !text[i - 1].isLetterOrDigit())) {
            val start = i + 1
            val match = named.firstOrNull { (name, _) ->
                start + name.length <= text.length &&
                    text.regionMatches(start, name, 0, name.length, ignoreCase = true) &&
                    (start + name.length == text.length || !text[start + name.length].isLetterOrDigit())
            }
            if (match != null) {
                val end = start + match.first.length - 1
                result += SalaMention(i..end, myId != null && match.second == myId)
                i = end + 1
                continue
            }
        }
        i++
    }
    return result
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ColumnScope.SalaChatTab(state: SalaState) {
    var text by rememberSaveable { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<SalaChatMessage?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var showEmojiPicker by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val roomId = state.room?.roomId.orEmpty()
    fun send(content: String, replyId: String? = null, nonce: String = "m${Random.nextLong().toULong()}", retry: Boolean = false) {
        scope.launch {
            if (SalaSession.sendChat(content, replyId, nonce) != null) {
                val lost = SalaFailedMessage(roomId, content, replyId, nonce)
                // A failed retry goes back to the front, so messages keep their order.
                SalaUi.failed = if (retry) listOf(lost) + SalaUi.failed else SalaUi.failed + lost
            }
            SalaSession.setTyping(false)
        }
    }
    val members = state.room?.members.orEmpty()
    val query = mentionQuery(text)

    val list = rememberLazyListState()
    // Follow new messages unless the user scrolled up to read.
    LaunchedEffect(state.chat.lastOrNull()?.id) {
        if (list.firstVisibleItemIndex <= 2) list.scrollToItem(0)
    }
    val room = state.room
    if (room != null && state.chat.isEmpty() && members.count { it.connected } == 1) {
        val share = rememberSalaShare(room.inviteCode)
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(Res.string.sala_ready), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(Res.string.sala_ready_hint), color = muted)
            Button(onClick = share, modifier = Modifier.padding(top = 12.dp)) {
                Text(stringResource(Res.string.sala_invite_short))
            }
        }
    } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, reverseLayout = true) {
        items(state.chat.asReversed(), key = { it.id }) { message ->
            val mine = message.memberId == state.memberId
            Row(SALA_ROW, horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
            if (!mine) {
                val avatar = members.firstOrNull { it.id == message.memberId }?.avatar
                PartyAvatar(message.memberName, avatar?.takeIf { it.startsWith("https://") }, color = null, size = 28.dp)
                Spacer(Modifier.width(8.dp))
            }
            Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                if (!mine) Text(message.memberName, style = MaterialTheme.typography.labelSmall, color = muted)
                Column(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (mine) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        )
                        .combinedClickable(
                            onClick = { selected = if (selected == message.id) null else message.id },
                            onLongClick = { replyTo = message },
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    message.replyTo?.let {
                        Text(
                            "${it.memberName}: ${it.text}",
                            style = MaterialTheme.typography.labelSmall,
                            color = muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val mentions = remember(message.text, members, state.memberId) {
                        mentionRanges(message.text, members, state.memberId)
                    }
                    SalaText(message.text, mentions)
                }
                if (message.reactions.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        message.reactions.forEach { (emoji, members) ->
                            Row(
                                Modifier.clickable { scope.launch { SalaSession.react(message.id, emoji) } }.padding(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SalaText(emoji)
                                if (members.size > 1) Text(" ${members.size}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                if (selected == message.id) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                        QUICK_REACTIONS.forEach { emoji ->
                            Column(
                                Modifier.clickable {
                                    selected = null
                                    scope.launch { SalaSession.react(message.id, emoji) }
                                }.padding(6.dp),
                            ) { SalaText(emoji) }
                        }
                        TextButton(onClick = { replyTo = message; selected = null }) {
                            Text(stringResource(Res.string.sala_reply))
                        }
                    }
                }
            }
            }
        }
    }
    if (state.typing.isNotEmpty()) {
        Text(stringResource(Res.string.sala_typing, state.typing.values.joinToString()), SALA_ROW,
            style = MaterialTheme.typography.bodySmall, color = muted)
    }
    replyTo?.let { target ->
        Row(SALA_ROW, verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.sala_replying, target.memberName, target.text),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = { replyTo = null }) { Icon(Icons.Rounded.Close, stringResource(Res.string.sala_cancel)) }
        }
    }
    if (picking) {
        LazyRow(SALA_ROW, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SALA_STICKERS) { name ->
                SalaSticker(
                    name,
                    Modifier.size(64.dp).clickable {
                        picking = false
                        send(stickerMessage(name))
                    },
                )
            }
        }
        QUICK_EMOJI.chunked(8).forEach { row ->
            Row(SALA_ROW, horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { emoji ->
                    Column(Modifier.clickable { text = (text + emoji).take(500) }.padding(6.dp)) { SalaText(emoji) }
                }
            }
        }
        TextButton(onClick = { showEmojiPicker = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(stringResource(Res.string.sala_emoji_more))
        }
    }
    if (showEmojiPicker) {
        SalaEmojiPicker(
            onPick = { text = (text + it).take(500) },
            onDismiss = { showEmojiPicker = false },
        )
    }
    if (query != null) {
        val suggestions = members
            .filter { it.name.trim().startsWith(query.query, ignoreCase = true) }
            .take(6)
        if (suggestions.isNotEmpty()) {
            LazyRow(SALA_ROW, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(suggestions, key = { it.id }) { member ->
                    val name = member.name.trim()
                    TextButton(onClick = { text = (text.take(query.start) + "@" + name + " ").take(500) }) {
                        Text("@" + name)
                    }
                }
            }
        }
    }
    val joinVoice = rememberJoinVoice()
    val voice by SalaVoice.state.collectAsStateWithLifecycle()
    Row(
        SALA_ROW.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QUICK_REACTIONS.forEach { emoji ->
            FilledTonalButton(
                onClick = { send(emoji) },
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) { SalaText(emoji) }
        }
    }
    SalaUi.failed.firstOrNull { it.roomId == roomId }?.let { failed ->
        Row(SALA_ROW, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.sala_not_sent),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                SalaText(failed.text)
            }
            TextButton(onClick = { SalaUi.failed -= failed; send(failed.text, failed.replyId, failed.nonce, retry = true) }) {
                Text(stringResource(Res.string.sala_retry))
            }
            TextButton(onClick = { SalaUi.failed -= failed }) { Text(stringResource(Res.string.sala_cancel)) }
        }
    }
    Row(SALA_ROW, verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { picking = !picking }) { SalaText("🙂") }
        NuvioInputField(
            value = text,
            onValueChange = {
                val started = text.isBlank() != it.isBlank()
                text = it.take(500)
                if (started) scope.launch { SalaSession.setTyping(it.isNotBlank()) }
            },
            placeholder = stringResource(Res.string.sala_message),
            modifier = Modifier.weight(1f),
        )
        if (text.isBlank() && !voice.joined && joinVoice != null) {
            IconButton(onClick = joinVoice, enabled = !voice.joining) {
                Icon(Icons.Rounded.Mic, stringResource(Res.string.sala_voice_join))
            }
        } else IconButton(
            enabled = text.isNotBlank(),
            onClick = {
                send(text, replyTo?.id)
                text = ""
                replyTo = null
                picking = false
                showEmojiPicker = false
            },
        ) { Icon(Icons.AutoMirrored.Rounded.Send, stringResource(Res.string.sala_send)) }
    }
}
