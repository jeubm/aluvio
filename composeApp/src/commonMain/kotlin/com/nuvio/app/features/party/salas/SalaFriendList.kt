package com.nuvio.app.features.party.salas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioToastController
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.sala_cancel
import nuvio.composeapp.generated.resources.sala_friend_accept
import nuvio.composeapp.generated.resources.sala_friend_asks
import nuvio.composeapp.generated.resources.sala_friend_in_room
import nuvio.composeapp.generated.resources.sala_friend_invite
import nuvio.composeapp.generated.resources.sala_friend_invited
import nuvio.composeapp.generated.resources.sala_friend_offline
import nuvio.composeapp.generated.resources.sala_friend_online
import nuvio.composeapp.generated.resources.sala_friends
import nuvio.composeapp.generated.resources.sala_error_connect
import nuvio.composeapp.generated.resources.sala_remove
import org.jetbrains.compose.resources.stringResource

/** Requests and friends. With [inviteCode] each friend can be invited, without it they can be removed. */
@Composable
internal fun SalaFriendList(inviteCode: String?, modifier: Modifier = Modifier) {
    val social by SalaFriends.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val failed = stringResource(Res.string.sala_error_connect)
    val invited = stringResource(Res.string.sala_friend_invited)
    LaunchedEffect(Unit) { SalaFriends.refresh() }
    if (social.friends.isEmpty() && social.requests.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(Res.string.sala_friends), style = MaterialTheme.typography.titleMedium)
        social.requests.forEach { person ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.sala_friend_asks, person.name), Modifier.weight(1f))
                TextButton(onClick = { scope.launch { if (!SalaFriends.answer(person.id, true)) NuvioToastController.show(failed) } }) {
                    Text(stringResource(Res.string.sala_friend_accept))
                }
                TextButton(onClick = { scope.launch { SalaFriends.answer(person.id, false) } }) {
                    Text(stringResource(Res.string.sala_cancel))
                }
            }
        }
        social.friends.sortedByDescending { it.online }.forEach { friend ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(friend.name)
                    Text(
                        stringResource(
                            when {
                                friend.inRoom -> Res.string.sala_friend_in_room
                                friend.online -> Res.string.sala_friend_online
                                else -> Res.string.sala_friend_offline
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (friend.online) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (inviteCode != null) {
                    TextButton(onClick = {
                        scope.launch { NuvioToastController.show(if (SalaFriends.invite(friend.id, inviteCode)) invited else failed) }
                    }) { Text(stringResource(Res.string.sala_friend_invite)) }
                } else {
                    IconButton(onClick = { scope.launch { SalaFriends.remove(friend.id) } }) {
                        Icon(Icons.Rounded.Close, stringResource(Res.string.sala_remove))
                    }
                }
            }
        }
    }
}
