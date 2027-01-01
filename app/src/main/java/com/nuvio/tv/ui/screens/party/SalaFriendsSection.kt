@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.party

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.party.ActiveParty
import com.nuvio.tv.core.party.PartyRepository
import com.nuvio.tv.ui.screens.settings.SettingsActionRow
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Requests and friends. In a room a friend can be invited and members added; outside it an invitation
 * can be accepted and a friend removed.
 * shortcut: the TV shows as online only while this is on screen; beat app-wide if that matters.
 */
@Composable
internal fun SalaFriendsSection(
    repository: PartyRepository,
    party: ActiveParty?,
    onJoin: (String) -> Unit = {},
) {
    val social by repository.friends.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<Int?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    fun attempt(done: Int? = null, action: suspend () -> Boolean) {
        scope.launch { message = if (action()) done else R.string.party_friend_failed }
    }
    LaunchedEffect(Unit) {
        while (true) {
            repository.refreshFriends()
            delay(30_000)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)) {
        social.invite?.takeIf { party == null }?.let { invite ->
            SettingsActionRow(
                title = stringResource(R.string.party_friend_invites_you, invite.from),
                subtitle = stringResource(R.string.party_tab_join),
                onClick = {
                    repository.dismissInvite()
                    onJoin(invite.code)
                },
                leadingIcon = Icons.Rounded.Groups,
            )
        }
        if (party != null) SalaRequests(repository, party)
        social.requests.forEach { person ->
            SettingsActionRow(
                title = stringResource(R.string.party_friend_asks, person.name),
                subtitle = stringResource(R.string.party_friend_accept),
                onClick = { attempt { repository.answerFriend(person.id, true) } },
                leadingIcon = Icons.Rounded.Groups,
            )
        }
        party?.members?.filter { it.id != party.memberId }?.forEach { member ->
            if (social.friends.none { it.name == member.displayName }) {
                SettingsActionRow(
                    title = stringResource(R.string.party_friend_add, member.displayName),
                    subtitle = null,
                    onClick = { attempt(R.string.party_friend_requested) { repository.addFriend(member.id) } },
                    leadingIcon = Icons.Rounded.Groups,
                )
            }
        }
        social.friends.sortedByDescending { it.online }.forEach { friend ->
            val status = stringResource(
                when {
                    friend.inRoom -> R.string.party_friend_in_room
                    friend.online -> R.string.party_friend_online
                    else -> R.string.party_friend_offline
                },
            )
            val action = stringResource(
                when {
                    party != null -> R.string.party_friend_invite
                    removing == friend.id -> R.string.party_friend_confirm_remove
                    else -> R.string.party_remove
                },
            )
            SettingsActionRow(
                title = friend.name,
                subtitle = "$status · $action",
                onClick = {
                    when {
                        party != null -> attempt(R.string.party_friend_invited) { repository.inviteFriend(friend.id, party.code) }
                        removing == friend.id -> attempt { repository.removeFriend(friend.id) }
                        else -> removing = friend.id
                    }
                },
                leadingIcon = Icons.Rounded.Groups,
            )
        }
        if (party == null && social.friends.isEmpty() && social.requests.isEmpty()) {
            Text(
                text = stringResource(R.string.party_friends_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = NuvioTheme.colors.TextSecondary,
            )
        }
        message?.let {
            Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextSecondary)
        }
    }
}

@Composable
private fun SalaRequests(repository: PartyRepository, party: ActiveParty) {
    val asks by repository.asks.collectAsStateWithLifecycle()
    @Composable
    fun ask(title: String, accept: Boolean, onClick: () -> Unit) = SettingsActionRow(
        title = title,
        subtitle = stringResource(if (accept) R.string.party_friend_accept else R.string.party_ask_reject),
        onClick = onClick,
        leadingIcon = Icons.Rounded.Groups,
    )
    asks.control.filterKeys { id -> party.members.any { it.id == id } }.forEach { (id, name) ->
        val title = stringResource(R.string.party_ask_control, name)
        ask(title, accept = true) { repository.answerControl(id, true) }
        ask(title, accept = false) { repository.answerControl(id, false) }
    }
    asks.link?.takeIf { party.isHost }?.let { name ->
        val title = stringResource(R.string.party_ask_link, name)
        ask(title, accept = true) { repository.answerLink(true) }
        ask(title, accept = false) { repository.answerLink(false) }
    }
    asks.playback.forEach { request ->
        val title = stringResource(askText(request.command.kind), request.memberName)
        ask(title, accept = true) { repository.answerPlayback(request.requestId, true) }
        ask(title, accept = false) { repository.answerPlayback(request.requestId, false) }
    }
}

internal fun askText(kind: String): Int = when (kind) {
    "play" -> R.string.party_ask_play
    "pause" -> R.string.party_ask_pause
    else -> R.string.party_ask_seek
}
