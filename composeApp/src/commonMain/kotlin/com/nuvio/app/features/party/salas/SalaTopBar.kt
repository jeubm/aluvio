package com.nuvio.app.features.party.salas

import com.aluvio.salas.onePerPerson
import androidx.compose.material3.AlertDialogDefaults
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioPanel
import com.nuvio.app.core.ui.Menu
import org.jetbrains.compose.resources.StringResource
import com.nuvio.app.features.player.AluvioPlayback
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.diagnostics.TextShare
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.party.PartyAvatar
import com.nuvio.app.features.party.formatPartyCode
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** What the bar over the video and the room below it share. */
internal data class SalaFailedMessage(val roomId: String, val text: String, val replyId: String?, val nonce: String)

internal object SalaUi {
    var tab by mutableIntStateOf(0)
    /** The last message seen on the chat tab, for its unread count. */
    var seenChatId by mutableStateOf<String?>(null)
    /** A message that did not go out, kept until it is retried or dropped. */
    var failed by mutableStateOf(emptyList<SalaFailedMessage>())
    /** Orientation of the player inside a room: null follows the phone, true is full screen, false upright. */
    var landscape by mutableStateOf<Boolean?>(null)
    /** The open player shows something else than the room does. */
    var otherMedia by mutableStateOf(false)

    /** A room was just created from inside the movie: offer to invite. */
    var justCreated by mutableStateOf(false)
}

private const val SHOWN_FACES = 3

/** Sends the invitation, or copies it where there is nothing to share with. */
@Composable
internal fun rememberSalaShare(inviteCode: String): () -> Unit {
    val clipboard = LocalClipboardManager.current
    val copied = stringResource(Res.string.sala_link_copied)
    val invitation = stringResource(
        Res.string.sala_invitation,
        formatPartyCode(inviteCode),
        SalaSession.inviteLink(inviteCode),
    )
    return {
        val send = TextShare.share
        if (send != null) {
            send(invitation)
        } else {
            clipboard.setText(AnnotatedString(invitation))
            NuvioToastController.show(copied)
        }
    }
}

/** Back, who is here and the room menu; it sits on top of the video. */
@Composable
internal fun SalaTopBar(state: SalaState, room: SalaSnapshot, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    var showTheme by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val manages = state.isHost || room.members.any { it.id == state.memberId && it.role == "cohost" }
    val share = rememberSalaShare(room.inviteCode)

    Row(modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.action_back), tint = Color.White)
            }
        }
        Spacer(Modifier.weight(1f))
        val here = room.members.onePerPerson(state.memberId).filter { it.connected }
        Row(
            Modifier.clickable(onClickLabel = stringResource(Res.string.sala_tab_people, here.size)) { SalaUi.tab = 2 }.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy((-8).dp),
        ) {
            here.take(SHOWN_FACES).forEach { member ->
                PartyAvatar(member.name, member.avatar?.takeIf { it.startsWith("https://") }, color = null, size = 30.dp)
            }
            if (here.size > SHOWN_FACES) PartyAvatar("+", null, color = null, size = 30.dp)
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreVert, stringResource(Res.string.sala_more), tint = Color.White)
            }
            Menu(expanded = menu, onDismissRequest = { menu = false }) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    room.title?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                    Text(
                        stringResource(Res.string.sala_code_value, formatPartyCode(room.inviteCode)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider()
                @Composable
                fun item(label: String, action: () -> Unit) {
                    DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; action() })
                }
                item(stringResource(Res.string.sala_invite_short), share)
                item(stringResource(Res.string.sala_qr)) { showQr = true }
                if (manages) item(stringResource(Res.string.sala_edit)) { editing = true }
                item(stringResource(Res.string.sala_theme)) { showTheme = true }
                val options by AluvioPlayback.state.collectAsState()
                @Composable
                fun toggle(label: StringResource, on: Boolean, set: (Boolean) -> Unit) =
                    item(stringResource(label) + if (on) "  ✓" else "") { set(!on) }
                if (state.isHost) toggle(Res.string.sala_skip_sponsors, options.roomSkipSponsors, AluvioPlayback::setRoomSkipSponsors)
                toggle(Res.string.sala_notify_messages, options.notifyMessages, AluvioPlayback::setNotifyMessages)
                toggle(Res.string.sala_notify_activity, options.notifyActivity, AluvioPlayback::setNotifyActivity)
                item(stringResource(if (state.isHost) Res.string.sala_end else Res.string.sala_leave)) { leaving = true }
            }
        }
    }

    if (showQr) {
        AlertDialog(
            modifier = Modifier.nuvioPanel(AlertDialogDefaults.shape, MaterialTheme.nuvio.colors.surfaceDialog),
            containerColor = Color.Transparent,
            onDismissRequest = { showQr = false },
            confirmButton = { TextButton(onClick = { showQr = false }) { Text(stringResource(Res.string.sala_cancel)) } },
            title = { Text(formatPartyCode(room.inviteCode)) },
            text = { SalaQrCode(SalaSession.inviteLink(room.inviteCode), Modifier.fillMaxWidth()) },
        )
    }
    if (showTheme) {
        SalaThemePickerDialog(SalaThemes.selectedFor(room.inviteCode).id, onSelect = { SalaThemes.select(room.inviteCode, it) }) {
            showTheme = false
        }
    }
    if (editing) {
        AlertDialog(
            modifier = Modifier.nuvioPanel(AlertDialogDefaults.shape, MaterialTheme.nuvio.colors.surfaceDialog),
            containerColor = Color.Transparent,
            onDismissRequest = { editing = false },
            confirmButton = { TextButton(onClick = { editing = false }) { Text(stringResource(Res.string.sala_cancel)) } },
            title = { Text(stringResource(Res.string.sala_edit)) },
            text = { RoomNames(room) { editing = false } },
        )
    }
    NuvioStatusModal(
        title = stringResource(if (state.isHost) Res.string.sala_end_title else Res.string.sala_leave_title),
        message = stringResource(if (state.isHost) Res.string.sala_end_message else Res.string.sala_leave_message),
        isVisible = leaving,
        destructive = true,
        confirmText = stringResource(if (state.isHost) Res.string.sala_end else Res.string.sala_leave),
        dismissText = stringResource(Res.string.sala_cancel),
        onConfirm = {
            leaving = false
            if (state.isHost) {
                RecentSalas.forget(room.inviteCode)
                SalaSession.end()
            } else {
                SalaSession.leave()
            }
        },
        onDismiss = { leaving = false },
    )
}
