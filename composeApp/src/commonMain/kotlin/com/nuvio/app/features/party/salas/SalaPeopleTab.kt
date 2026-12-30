package com.nuvio.app.features.party.salas

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioInputField
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.NuvioStatusModal
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ColumnScope.SalaPeopleTab(state: SalaState, room: SalaSnapshot) {
    val scope = rememberCoroutineScope()
    var kicking by remember { mutableStateOf<SalaMember?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var nickname by rememberSaveable { mutableStateOf("") }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val me = room.members.firstOrNull { it.id == state.memberId }
    val cohost = me?.role == "cohost"

    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(room.members, key = { it.id }) { member ->
            Row(SALA_ROW, verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(member.name.take(1).uppercase())
                    val avatar = member.avatar
                    if (avatar?.startsWith("https://") == true) {
                        AsyncImage(avatar, null, Modifier.size(40.dp), contentScale = ContentScale.Crop)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(member.name)
                    val role = stringResource(
                        when {
                            member.id == room.hostId -> Res.string.sala_host
                            member.role == "cohost" -> Res.string.sala_cohost
                            else -> Res.string.sala_guest
                        },
                    )
                    val status = stringResource(
                        when {
                            !member.connected -> Res.string.sala_away
                            member.status == "loading" -> Res.string.sala_status_loading
                            member.status == "buffering" -> Res.string.sala_status_buffering
                            member.status == "behind" -> Res.string.sala_status_behind
                            member.status == "ready" -> Res.string.sala_status_watching
                            else -> Res.string.sala_status_browsing
                        },
                    )
                    Text("$role · $status", style = MaterialTheme.typography.bodySmall, color = muted)
                }
                val canRemove = member.id != state.memberId && (state.isHost || (cohost && member.role == "guest" && member.id != room.hostId))
                if (canRemove) {
                    Box {
                        IconButton(onClick = { menuFor = member.id }) {
                            Icon(Icons.Rounded.MoreVert, stringResource(Res.string.sala_member_options))
                        }
                        DropdownMenu(expanded = menuFor == member.id, onDismissRequest = { menuFor = null }) {
                            if (state.isHost) {
                                val isCohost = member.role == "cohost"
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (isCohost) Res.string.sala_remove_cohost else Res.string.sala_make_cohost)) },
                                    onClick = { menuFor = null; scope.launch { SalaSession.setCohost(member.id, !isCohost) } },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.sala_transfer)) },
                                    onClick = { menuFor = null; scope.launch { SalaSession.transfer(member.id) } },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.sala_kick)) },
                                onClick = { menuFor = null; kicking = member },
                            )
                        }
                    }
                }
            }
        }
        if (state.isHost) item {
            Setting(Res.string.sala_only_me, Res.string.sala_only_me_hint, room.controlMode == "host") {
                scope.launch { SalaSession.setShared(!it) }
            }
            Setting(Res.string.sala_lock, Res.string.sala_lock_hint, room.locked) {
                scope.launch { SalaSession.setLocked(it) }
            }
            if (state.isHost) Setting(Res.string.sala_pinned, Res.string.sala_pinned_hint, room.pinned) {
                scope.launch { SalaSession.setOption("pinned", it) }
            }
            Row(SALA_ROW) {
                TextButton(onClick = { scope.launch { SalaSession.newCode() } }) { Text(stringResource(Res.string.sala_new_code)) }
                TextButton(onClick = { scope.launch { SalaSession.unbanAll() } }) { Text(stringResource(Res.string.sala_unban)) }
            }
        }
        item {
            Column(SALA_ROW) {
                NuvioInputField(nickname, { nickname = it.take(40) }, stringResource(Res.string.sala_nickname))
                NuvioPrimaryButton(stringResource(Res.string.sala_save), enabled = nickname.isNotBlank()) {
                    val next = nickname
                    nickname = ""
                    scope.launch { SalaSession.rename(next) }
                }
            }
        }
    }
    NuvioStatusModal(
        title = stringResource(Res.string.sala_kick_title, kicking?.name.orEmpty()),
        message = stringResource(Res.string.sala_kick_message),
        isVisible = kicking != null,
        destructive = true,
        confirmText = stringResource(Res.string.sala_kick),
        dismissText = stringResource(Res.string.sala_cancel),
        onConfirm = {
            val member = kicking
            kicking = null
            if (member != null) scope.launch { SalaSession.kick(member.id) }
        },
        onDismiss = { kicking = null },
    )
}

@Composable
private fun Setting(
    label: org.jetbrains.compose.resources.StringResource,
    hint: org.jetbrains.compose.resources.StringResource,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(SALA_ROW.clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(label))
            Text(stringResource(hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
