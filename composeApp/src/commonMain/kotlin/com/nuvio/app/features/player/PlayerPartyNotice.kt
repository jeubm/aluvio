package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.party.PartyAvatar
import com.nuvio.app.features.party.PartyChat
import com.nuvio.app.features.party.PartyChatMessage
import com.nuvio.app.features.party.PartyMember
import com.nuvio.app.features.party.salas.SalaSticker
import com.nuvio.app.features.party.salas.SalaText
import com.nuvio.app.features.party.salas.stickerOf
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.sala_player_reply_hint
import nuvio.composeapp.generated.resources.sala_player_send
import org.jetbrains.compose.resources.stringResource

private val QUICK_REPLY_EMOJI = listOf("👍", "❤️", "😂", "😮", "🔥", "🍿")
private const val NOTICE_TEXT_LIMIT = 140
private const val QUICK_REPLY_LIMIT = 120

/** S-31 (B1): a discreet chat bubble over the landscape player, with an inline quick reply. */
@Composable
internal fun PartyChatNotice(
    message: PartyChatMessage,
    members: List<PartyMember>,
    replyOpen: Boolean,
    onToggleReply: () -> Unit,
    onDismiss: () -> Unit,
    onSent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.nuvio
    val member = members.firstOrNull { it.id == message.memberId }
    val author = member?.displayName ?: message.name
    val sticker = stickerOf(message.body)
    Column(modifier = modifier.widthIn(max = 320.dp)) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(onClick = onToggleReply)
                .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PartyAvatar(
                name = author,
                imageUrl = member?.avatarUrl ?: message.avatarUrl,
                color = message.avatarColor,
                size = 22.dp,
                ringColor = Color.Transparent,
            )
            if (sticker != null) {
                SalaSticker(sticker, Modifier.size(30.dp))
            } else {
                CompositionLocalProvider(
                    LocalContentColor provides Color.White,
                    LocalTextStyle provides MaterialTheme.typography.labelLarge,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$author:",
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(5.dp))
                        val body = if (message.body.length > NOTICE_TEXT_LIMIT) {
                            message.body.take(NOTICE_TEXT_LIMIT) + "…"
                        } else {
                            message.body
                        }
                        SalaText(body)
                    }
                }
            }
        }
        if (replyOpen) {
            Column(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    QUICK_REPLY_EMOJI.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable {
                                    PartyChat.send(emoji)
                                    onSent()
                                }
                                .padding(horizontal = 7.dp, vertical = 4.dp),
                        ) {
                            CompositionLocalProvider(LocalContentColor provides Color.White) {
                                SalaText(emoji)
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(Res.string.action_close),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                var text by remember(message.key) { mutableStateOf("") }
                val send = {
                    if (text.isNotBlank()) {
                        PartyChat.send(text)
                        text = ""
                        onSent()
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it.take(QUICK_REPLY_LIMIT) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelLarge.copy(color = Color.White),
                        cursorBrush = SolidColor(tokens.colors.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { send() }),
                        decorationBox = { field ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (text.isEmpty()) {
                                    Text(
                                        text = stringResource(Res.string.sala_player_reply_hint),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White.copy(alpha = 0.6f),
                                        maxLines = 1,
                                    )
                                }
                                field()
                            }
                        },
                    )
                    IconButton(onClick = send, enabled = text.isNotBlank(), modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(Res.string.sala_player_send),
                            tint = if (text.isNotBlank()) tokens.colors.accent else Color.White.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}
