package com.nuvio.tv.ui.screens.party

import androidx.tv.material3.MaterialTheme
import com.nuvio.tv.core.party.SalaMeta
import com.nuvio.tv.core.party.SalaMedia
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import android.content.Context
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.party.GroupYouTube
import com.nuvio.tv.core.party.PartyMedia
import com.nuvio.tv.core.party.PartyMember
import com.nuvio.tv.core.party.SalaDiary
import com.nuvio.tv.core.party.SalaSession
import com.nuvio.tv.core.party.formatPartyCode
import com.nuvio.tv.core.party.toSalaMedia
import com.nuvio.tv.core.party.toSalaMeta
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.screens.settings.SettingsActionRow
import com.nuvio.tv.ui.screens.settings.SettingsToggleRow
import com.nuvio.tv.ui.theme.NuvioTheme
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/** Host and cohost run the room from here; a guest asks. */
@Composable
internal fun SalaRoomDialog(onClose: () -> Unit) {
    val state by SalaSession.state.collectAsStateWithLifecycle()
    val room = state.room ?: return
    val scope = rememberCoroutineScope()
    var notice by remember { mutableStateOf<Int?>(null) }
    fun send(action: suspend () -> String?) {
        scope.launch { notice = if (action() == null) R.string.sala_sent else R.string.sala_failed }
    }
    val manages = room.hostId == state.memberId || room.members.any { it.id == state.memberId && it.role == "cohost" }

    NuvioDialog(onDismiss = onClose, title = stringResource(R.string.sala_options), width = 640.dp, usePlatformDefaultWidth = false) {
        Column(
            Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
        val context = LocalContext.current
        if (manages) {
            SalaTextRow(R.string.sala_name, room.title.orEmpty(), 60) { send { SalaSession.setText("title", it) } }
            SalaTextRow(R.string.sala_topic, room.topic.orEmpty(), 120) { send { SalaSession.setText("topic", it) } }
            SettingsToggleRow(
                title = stringResource(R.string.sala_locked), subtitle = null, checked = room.locked,
                onToggle = { send { SalaSession.setLocked(!room.locked) } },
            )
            SettingsToggleRow(
                title = stringResource(R.string.sala_pinned), subtitle = null, checked = room.pinned,
                onToggle = { send { SalaSession.setOption("pinned", !room.pinned) } },
            )
            SettingsActionRow(title = stringResource(R.string.sala_new_code), subtitle = room.inviteCode, onClick = { send { SalaSession.newCode() } })
            SettingsActionRow(title = stringResource(R.string.sala_unban), subtitle = null, onClick = { send { SalaSession.unbanAll() } })
        } else {
            SettingsActionRow(title = stringResource(R.string.sala_ask_control), subtitle = null, onClick = { send { SalaSession.askControl() } })
            SettingsActionRow(title = stringResource(R.string.sala_ask_link), subtitle = null, onClick = { send { SalaSession.askLink() } })
            val playing = room.playback.playing
            SettingsActionRow(
                title = stringResource(if (playing) R.string.sala_ask_pause else R.string.sala_ask_play), subtitle = null,
                onClick = { send { SalaSession.requestPlayback(if (playing) "pause" else "play") } },
            )
        }
        if (room.hostId == state.memberId) {
            var skip by remember { mutableStateOf(GroupYouTube.skipSponsorsForRoom) }
            SettingsToggleRow(
                title = stringResource(R.string.sala_skip_sponsors), subtitle = null, checked = skip,
                onToggle = {
                    skip = !skip
                    GroupYouTube.skipSponsorsForRoom = skip
                    context.getSharedPreferences("aluvio_sala", Context.MODE_PRIVATE).edit().putBoolean("room_sponsors", skip).apply()
                },
            )
        }
        // Each OK moves to the next theme; only this TV changes.
        val theme = SalaThemes.selected(context, room.inviteCode)
        SettingsActionRow(
            title = stringResource(R.string.sala_theme), subtitle = null, value = stringResource(theme.label),
            onClick = { SalaThemes.next(context, room.inviteCode) },
        )
        val nickname = room.members.firstOrNull { it.id == state.memberId }?.name.orEmpty()
        SalaTextRow(R.string.sala_nickname, nickname, 24) { if (it.isNotBlank()) send { SalaSession.rename(it) } }
        notice?.let { Text(stringResource(it), color = NuvioTheme.colors.TextSecondary) }
        }
    }
}

@Composable
private fun SalaTextRow(label: Int, current: String, limit: Int, onDone: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    SettingsActionRow(title = stringResource(label), subtitle = null, value = current, onClick = { editing = true })
    if (editing) NuvioDialog(onDismiss = { editing = false }, title = stringResource(label)) {
        var value by remember { mutableStateOf(current) }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocusAfterFrames() }
        OutlinedTextField(
            value = value,
            onValueChange = { value = it.take(limit) },
            singleLine = true,
            modifier = Modifier.focusRequester(focus),
            textStyle = androidx.compose.ui.text.TextStyle(color = NuvioTheme.colors.TextPrimary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone(value.trim()); editing = false }),
        )
    }
}

@Composable
internal fun SalaMemberDialog(member: PartyMember, onRemove: () -> Unit, onDismiss: () -> Unit) {
    val state by SalaSession.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val cohost = state.room?.members?.any { it.id == member.id && it.role == "cohost" } == true
    NuvioDialog(onDismiss = onDismiss, title = member.displayName) {
        SettingsActionRow(
            title = stringResource(R.string.sala_make_host), subtitle = null,
            onClick = { scope.launch { SalaSession.transfer(member.id); onDismiss() } },
        )
        SettingsActionRow(
            title = stringResource(if (cohost) R.string.sala_unmake_cohost else R.string.sala_make_cohost), subtitle = null,
            onClick = { scope.launch { SalaSession.setRole(member.id, !cohost); onDismiss() } },
        )
        SettingsActionRow(title = stringResource(R.string.party_remove), subtitle = null, onClick = { onDismiss(); onRemove() })
    }
}

/** OK on an entry goes up one star, and back to none after five. */
@Composable
internal fun SalaDiaryDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val store = remember { context.getSharedPreferences("aluvio_sala", Context.MODE_PRIVATE) }
    var entries by remember { mutableStateOf(SalaDiary.list(store)) }
    NuvioDialog(onDismiss = onClose, title = stringResource(R.string.sala_diary), width = 640.dp, usePlatformDefaultWidth = false) {
        if (entries.isEmpty()) Text(stringResource(R.string.sala_diary_empty), color = NuvioTheme.colors.TextSecondary)
        LazyColumn(Modifier.heightIn(max = 340.dp)) {
            items(entries, key = { it.id }) { entry ->
                SettingsActionRow(
                    title = entry.title,
                    subtitle = listOfNotNull(
                        DateFormat.getDateInstance().format(Date(entry.watchedAtMs)),
                        stringResource(R.string.sala_diary_with, entry.people),
                        entry.note.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    value = "★".repeat(entry.stars),
                    onClick = {
                        SalaDiary.rate(store, entry.id, (entry.stars + 1) % 6)
                        entries = SalaDiary.list(store)
                    },
                )
            }
        }
    }
}

/** One dialog for the title page and each episode: start a room with it, play it there or queue it. */
@Composable
internal fun SalaWatchDialog(media: PartyMedia, onClose: () -> Unit) {
    val repository = LocalSalaParty.current ?: return
    val party = repository.state.collectAsStateWithLifecycle().value.party
    val scope = rememberCoroutineScope()
    var notice by remember { mutableStateOf<Int?>(null) }
    val shared = media.toSalaMedia()
    val first = remember { FocusRequester() }
    LaunchedEffect(party == null) { first.requestFocusAfterFrames() }
    fun send(action: suspend () -> Boolean) {
        scope.launch { notice = if (action()) R.string.sala_watch_done else R.string.sala_failed }
    }

    NuvioDialog(onDismiss = onClose, title = stringResource(R.string.sala_watch), subtitle = media.title) {
        when {
            shared == null -> Text(stringResource(R.string.sala_watch_unavailable), color = NuvioTheme.colors.TextSecondary)
            party == null -> SettingsActionRow(
                title = stringResource(R.string.sala_watch_create), subtitle = null,
                modifier = Modifier.focusRequester(first),
                onClick = { send { (repository.create(media) == null).also { if (it) { SalaOpen.watch.value = media; onClose() } } } },
            )
            party.canControl -> {
                SettingsActionRow(
                    title = stringResource(R.string.sala_watch_now), subtitle = null,
                    modifier = Modifier.focusRequester(first),
                    onClick = { send { (SalaSession.load(shared, media.toSalaMeta()) == null).also { if (it) { SalaOpen.watch.value = media; onClose() } } } },
                )
                SettingsActionRow(
                    title = stringResource(R.string.sala_watch_queue), subtitle = null,
                    onClick = {
                        val name = listOfNotNull(media.title, media.episodeTitle).joinToString(" · ")
                        send { SalaSession.enqueue(shared, name, media.toSalaMeta()) == null }
                    },
                )
            }
            else -> Text(stringResource(R.string.sala_watch_host_only), color = NuvioTheme.colors.TextSecondary)
        }
        party?.let { Text(formatPartyCode(it.code), color = NuvioTheme.colors.TextPrimary) }
        notice?.let { Text(stringResource(it), color = NuvioTheme.colors.TextSecondary) }
    }
}

/** «Ver en grupo» for a YouTube video: opens a room if there is none, and starts sharing from [positionMs]. */
@Composable
internal fun SalaVideoDialog(videoId: String, title: String, positionMs: () -> Long, onPlay: () -> Unit, onClose: () -> Unit) {
    val repository = LocalSalaParty.current ?: return
    val party = repository.state.collectAsStateWithLifecycle().value.party
    val scope = rememberCoroutineScope()
    var notice by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val shared = SalaMedia(kind = "youtube", videoId = videoId)
    val meta = SalaMeta(title = title.take(120))
    val sharing = SalaSession.state.collectAsStateWithLifecycle().value.room?.playback?.media?.videoId == videoId
    val first = remember { FocusRequester() }
    LaunchedEffect(party == null, sharing) { first.requestFocusAfterFrames() }
    fun send(done: Int, action: suspend () -> Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            notice = if (action()) done else R.string.sala_failed
            busy = false
        }
    }
    // Once the video is shared, go to it with the room beside it.
    suspend fun load(): Boolean = (SalaSession.load(shared, meta, positionMs(), playing = true) == null).also {
        if (it) {
            SalaOpen.panel = true
            onPlay()
            onClose()
        }
    }

    NuvioDialog(onDismiss = onClose, title = stringResource(R.string.sala_watch), subtitle = title) {
        when {
            party == null -> SettingsActionRow(
                title = stringResource(R.string.sala_watch_create), subtitle = null,
                modifier = Modifier.focusRequester(first),
                onClick = { send(R.string.sala_watch_created) { repository.createEmpty() == null && load() } },
            )
            // Already shared: the only thing left is going to it.
            sharing -> SettingsActionRow(
                title = stringResource(R.string.sala_watch_now), subtitle = null,
                modifier = Modifier.focusRequester(first),
                onClick = { SalaOpen.panel = true; onPlay(); onClose() },
            )
            party.canControl -> {
                SettingsActionRow(
                    title = stringResource(R.string.sala_watch_now), subtitle = null,
                    modifier = Modifier.focusRequester(first),
                    onClick = { send(R.string.sala_watch_created) { load() } },
                )
                SettingsActionRow(
                    title = stringResource(R.string.sala_watch_queue), subtitle = null,
                    onClick = { send(R.string.sala_watch_done) { SalaSession.enqueue(shared, title.take(120), meta) == null } },
                )
            }
            else -> Text(stringResource(R.string.sala_watch_host_only), color = NuvioTheme.colors.TextSecondary)
        }
        party?.let { Text(formatPartyCode(it.code), style = MaterialTheme.typography.headlineMedium, color = NuvioTheme.colors.TextPrimary) }
        notice?.let { Text(stringResource(it), color = NuvioTheme.colors.TextSecondary) }
    }
}
