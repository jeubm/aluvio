package com.nuvio.app.features.party.salas

import com.nuvio.app.features.party.PartyChat
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.diagnostics.TextShare
import com.nuvio.app.core.ui.LocalNuvioThemeTokens
import com.nuvio.app.core.ui.NuvioInputField
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.ResizeForKeyboard
import com.nuvio.app.core.ui.SalaPalette
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioAmbientBackground
import com.nuvio.app.core.ui.nuvioPanelBackground
import com.nuvio.app.features.party.PartyMedia
import com.nuvio.app.features.party.formatPartyCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode

internal val SALA_ROW = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)

private enum class LobbyPreview { Loading, Found, Missing, Failed }

@Composable
fun SalaScreen(initialCode: String, onBack: () -> Unit, onWatch: (PartyMedia) -> Unit, onWatchVideo: (String) -> Unit) {
    val state by SalaSession.state.collectAsStateWithLifecycle()
    InvitedElsewhere(initialCode, state.room?.inviteCode)
    ResizeForKeyboard()
    Column(Modifier.fillMaxSize().nuvioAmbientBackground().imePadding().navigationBarsPadding()) {
        val room = state.room
        val pending = SalaActions.pending
        if (pending != null) {
            CreatingRoom(pending, onBack)
            return@Column
        }
        if (room == null) {
            NuvioScreenHeader(
                title = stringResource(Res.string.party_title),
                modifier = Modifier.padding(horizontal = 16.dp),
                onBack = onBack,
            )
        }
        // No Surface here, so text would default to black.
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            if (room == null) {
                Lobby(initialCode)
            } else {
                SalaRoomPanel(state, room, Modifier.weight(1f).statusBarsPadding(), onWatch = onWatch, onWatchVideo = onWatchVideo, onBack = onBack)
            }
        }
    }
}

/** The room opens at once; this stands in while the server creates it. */
@Composable
private fun CreatingRoom(candidate: SalaCandidate, onBack: () -> Unit) {
    val image = candidate.meta?.background ?: candidate.meta?.poster
    val empty = MaterialTheme.colorScheme.surfaceVariant
    Box(
        Modifier.statusBarsPadding().fillMaxWidth().aspectRatio(16f / 9f)
            .then(if (image == null) Modifier.nuvioPanelBackground(empty) else Modifier.background(Color.Black)),
    ) {
        AsyncImage(
            model = image,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().alpha(0.5f),
            contentScale = ContentScale.Crop,
        )
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.action_back), tint = Color.White)
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Color.White)
            Text(stringResource(Res.string.sala_creating), Modifier.padding(top = 8.dp), color = Color.White)
        }
    }
    // Outside the content colour provider below, so it would default to black.
    Text(candidate.title, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium)
}

/** The room in its own colors. [embedded] is the portrait player, which already shows the video. */
@Composable
internal fun SalaRoomPanel(
    state: SalaState,
    room: SalaSnapshot,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    onWatch: (PartyMedia) -> Unit = {},
    onWatchVideo: (String) -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val code = room.inviteCode
    val salaTheme = SalaThemes.selectedFor(code)
    val tokens = MaterialTheme.nuvio
    val accent = salaTheme.accent
    var themedTokens = tokens
    var themedScheme = MaterialTheme.colorScheme
    if (accent != null) {
        val onAccent = if (accent.luminance() > 0.5f) SalaPalette.onLightAccent else SalaPalette.onDarkAccent
        themedTokens = tokens.copy(
            colors = tokens.colors.copy(accent = accent, accentStrong = accent, focusRing = accent, onAccent = onAccent),
        )
        themedScheme = themedScheme.copy(
            primary = accent,
            onPrimary = onAccent,
            secondary = accent,
            onSecondary = onAccent,
            tertiary = accent,
            onTertiary = onAccent,
        )
    }
    MaterialTheme(colorScheme = themedScheme) {
        CompositionLocalProvider(
            LocalNuvioThemeTokens provides themedTokens,
            LocalContentColor provides MaterialTheme.colorScheme.onBackground,
        ) {
            // The room screen already draws the app gradient; the player needs its own.
            val background = salaTheme.background?.let { Modifier.background(it) }
                ?: if (embedded) Modifier.nuvioAmbientBackground() else Modifier
            // Landscape or an open keyboard: keep the chat and its box, drop the extras.
            BoxWithConstraints(modifier.fillMaxWidth().then(background)) {
                val compact = maxHeight < 480.dp
                Column(Modifier.fillMaxSize()) {
                    Room(
                        state,
                        room,
                        onWatch,
                        onWatchVideo,
                        compact,
                        embedded,
                        onBack,
                    )
                }
            }
        }
    }
}

/** An invitation opened while already in another room. */
@Composable
private fun InvitedElsewhere(invited: String, current: String?) {
    var answered by rememberSaveable(invited) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val failed = stringResource(Res.string.sala_error_connect)
    NuvioStatusModal(
        title = stringResource(Res.string.sala_switch_title),
        message = stringResource(Res.string.sala_switch_message, formatPartyCode(invited)),
        isVisible = !answered && current != null && invited.length == 8 && !invited.equals(current, ignoreCase = true),
        confirmText = stringResource(Res.string.sala_join),
        dismissText = stringResource(Res.string.sala_cancel),
        onConfirm = {
            answered = true
            scope.launch {
                SalaSession.leave()
                try {
                    SalaSession.join(invited, salaUserName(), salaUserAvatar())
                } catch (_: SalaException) {
                    NuvioToastController.show(failed)
                }
            }
        },
        onDismiss = { answered = true },
    )
}

@Composable
private fun Lobby(initialCode: String) {
    var code by rememberSaveable { mutableStateOf(initialCode) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val failed = stringResource(Res.string.sala_error_connect)
    val notFound = stringResource(Res.string.sala_error_code)
    val banned = stringResource(Res.string.sala_error_banned)
    val locked = stringResource(Res.string.sala_error_locked)
    val full = stringResource(Res.string.sala_error_full)
    fun enter(request: suspend () -> Unit) {
        busy = true
        scope.launch {
            try {
                request()
            } catch (error: SalaException) {
                NuvioToastController.show(
                    when (error.code) {
                        "INVALID_INVITE", "INVALID_INPUT" -> notFound
                        "BANNED" -> banned
                        "LOCKED" -> locked
                        "CAPACITY" -> full
                        else -> failed
                    },
                )
            } finally {
                busy = false
            }
        }
    }
    var recent by remember { mutableStateOf(RecentSalas.list()) }
    var preview by remember { mutableStateOf<LobbyPreview?>(null) }
    var previewCount by remember { mutableStateOf(0 to 0) }
    var previewHost by remember { mutableStateOf<String?>(null) }
    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewWatching by remember { mutableStateOf<String?>(null) }
    var showDiary by remember { mutableStateOf(false) }
    LaunchedEffect(code) {
        if (code.length < 8) {
            preview = null
            previewHost = null
            previewTitle = null
            return@LaunchedEffect
        }
        preview = LobbyPreview.Loading
        delay(350)
        try {
            val result = SalaSession.preview(code)
            if (result["exists"]?.jsonPrimitive?.content == "true") {
                previewCount = (result["memberCount"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0) to
                    (result["maxMembers"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0)
                previewHost = (result["hostName"] as? JsonPrimitive)?.contentOrNull
                previewTitle = (result["title"] as? JsonPrimitive)?.contentOrNull
                previewWatching = (result["watching"] as? JsonPrimitive)?.contentOrNull
                preview = LobbyPreview.Found
            } else {
                previewHost = null
                previewTitle = null
                preview = LobbyPreview.Missing
            }
        } catch (_: SalaException) {
            previewHost = null
            previewTitle = null
            preview = LobbyPreview.Failed
        }
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(Res.string.sala_new_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Res.string.sala_new_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
        NuvioPrimaryButton(stringResource(Res.string.sala_create), enabled = !busy) {
            enter { SalaSession.create(salaUserName(), salaUserAvatar()) }
        }
        NuvioInputField(code, { code = it.filterNot(Char::isWhitespace).take(8) }, stringResource(Res.string.sala_code))
        when (preview) {
            LobbyPreview.Loading -> Text(stringResource(Res.string.sala_preview_checking), color = MaterialTheme.colorScheme.onSurfaceVariant)
            LobbyPreview.Found -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(Res.string.sala_preview_found, previewCount.first, previewCount.second),
                    color = MaterialTheme.colorScheme.primary,
                )
                previewHost?.takeIf { it.isNotBlank() }?.let {
                    Text(stringResource(Res.string.sala_preview_host, it), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                previewTitle?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                previewWatching?.takeIf { it.isNotBlank() }?.let {
                    Text(stringResource(Res.string.sala_preview_watching, it), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            LobbyPreview.Missing -> Text(stringResource(Res.string.sala_error_code), color = MaterialTheme.colorScheme.error)
            LobbyPreview.Failed -> Text(stringResource(Res.string.sala_preview_failed), color = MaterialTheme.colorScheme.onSurfaceVariant)
            null -> Unit
        }
        NuvioPrimaryButton(stringResource(Res.string.sala_join), enabled = !busy && code.length == 8) {
            enter { SalaSession.join(code, salaUserName(), salaUserAvatar()) }
        }
        SalaFriendList(inviteCode = null)
        if (showDiary) SalaDiaryDialog { showDiary = false }
        TextButton(onClick = { showDiary = true }, enabled = !busy) {
            Text(stringResource(Res.string.sala_diary))
        }
        if (recent.isNotEmpty()) Text(stringResource(Res.string.sala_recent), style = MaterialTheme.typography.titleMedium)
        recent.forEach { sala ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    enabled = !busy,
                    onClick = { enter { SalaSession.join(sala.code, salaUserName(), salaUserAvatar()) } },
                    modifier = Modifier.weight(1f),
                ) { Text(sala.title.ifEmpty { formatPartyCode(sala.code) }) }
                IconButton(onClick = {
                    RecentSalas.forget(sala.code)
                    recent = RecentSalas.list()
                }) { Icon(Icons.Rounded.Close, stringResource(Res.string.sala_remove)) }
            }
        }
    }
}

@Composable
private fun ColumnScope.Room(
    state: SalaState,
    room: SalaSnapshot,
    onWatch: (PartyMedia) -> Unit,
    onWatchVideo: (String) -> Unit,
    compact: Boolean,
    embedded: Boolean,
    onBack: (() -> Unit)?,
) {
    SalaAlerts.askPermission?.invoke()
    LaunchedEffect(room.inviteCode, room.title) { RecentSalas.remember(room.inviteCode, room.title.orEmpty()) }
    val me = room.members.firstOrNull { it.id == state.memberId }
    val manages = state.isHost || me?.role == "cohost"
    val scope = rememberCoroutineScope()
    val requestFailed = stringResource(Res.string.sala_error_request)
    LaunchedEffect(state.playbackAnswer) {
        if (state.playbackAnswer != null) {
            delay(4000)
            SalaSession.clearPlaybackAnswer()
        }
    }

    val playing = room.playback.media
    if (playing != null && !compact && !embedded) {
        val image = room.playback.meta?.let { it.background ?: it.poster }?.takeIf { it.isNotBlank() }
        Box {
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    .nuvioPanelBackground(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable {
                        val videoId = playing.videoId
                        if (playing.kind == "youtube" && videoId != null) onWatchVideo(videoId)
                        else onWatch(room.playback.toPartyMedia())
                    },
                contentAlignment = Alignment.Center,
            ) {
                // Under the image: it shows when the addon gives none, or it fails to load.
                room.playback.meta?.title?.let {
                    Text(it, Modifier.align(Alignment.BottomCenter).padding(16.dp), style = MaterialTheme.typography.titleMedium, maxLines = 2)
                }
                if (image != null) {
                    AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                FilledIconButton(
                    onClick = {
                        val videoId = playing.videoId
                        if (playing.kind == "youtube" && videoId != null) onWatchVideo(videoId)
                        else onWatch(room.playback.toPartyMedia())
                    },
                    modifier = Modifier.size(56.dp),
                ) { Icon(Icons.Rounded.PlayArrow, stringResource(Res.string.sala_watch)) }
            }
            SalaTopBar(state, room, onBack)
        }
    } else if (!embedded) {
        SalaTopBar(state, room, onBack)
        if (playing == null) Text(stringResource(Res.string.sala_nothing), SALA_ROW, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (!state.connected) {
        Text(stringResource(Res.string.sala_reconnecting), SALA_ROW, style = MaterialTheme.typography.bodySmall)
    }
    val connectedNames = room.members.filter { it.connected }.map { it.name }
    LaunchedEffect(room.inviteCode, playing, room.playback.meta?.title, room.playback.meta?.poster, connectedNames) {
        if (playing != null) {
            val title = room.titleOf(playing).takeIf { it.isNotBlank() } ?: return@LaunchedEffect
            SalaDiary.record(
                code = room.inviteCode,
                title = title,
                poster = room.playback.meta?.poster,
                watchedAtMs = SalaSession.nowMs(),
                people = room.members.filter { it.connected && it.id != state.memberId }.map { it.name },
                media = playing,
            )
        }
    }
    SalaRequestRows(state)
    state.playbackAnswer?.let { answer ->
        Text(
            stringResource(if (answer.accepted) Res.string.sala_request_accepted else Res.string.sala_request_rejected),
            SALA_ROW,
            style = MaterialTheme.typography.bodySmall,
            color = if (answer.accepted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
    }
    val tab = SalaUi.tab
    val inCall = SalaVoice.state.collectAsStateWithLifecycle().value.joined
    if (!compact || inCall) SalaVoiceBar(room, state.memberId)
    val lastChatId = state.chat.lastOrNull()?.id
    LaunchedEffect(tab, lastChatId) {
        if (tab == 0) {
            // Empty, not null: a chat seen with nothing in it still counts what arrives later.
            SalaUi.seenChatId = lastChatId.orEmpty()
            // The player's badge counts the same messages.
            PartyChat.markRead()
        }
    }
    val unread = if (tab == 0) 0 else unreadChat(state.chat, SalaUi.seenChatId, state.memberId)
    TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
        listOf(
            stringResource(Res.string.sala_tab_chat) + if (unread > 0) " ($unread)" else "",
            stringResource(Res.string.sala_tab_queue, room.queue.size),
            stringResource(Res.string.sala_tab_people, room.members.size),
        ).forEachIndexed { index, label ->
            Tab(selected = tab == index, onClick = { SalaUi.tab = index }, text = { Text(label) })
        }
    }
    when (tab) {
        0 -> SalaChatTab(state)
        1 -> SalaQueueTab(state, room)
        else -> SalaPeopleTab(state, room)
    }
}

@Composable
internal fun SalaRequestRows(state: SalaState) {
    val scope = rememberCoroutineScope()
    state.playbackRequests.forEach { request ->
        val label = when (request.command.kind) {
            "play" -> stringResource(Res.string.sala_request_play, request.memberName)
            "pause" -> stringResource(Res.string.sala_request_pause, request.memberName)
            else -> stringResource(Res.string.sala_request_seek, request.memberName)
        }
        Row(SALA_ROW, verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { scope.launch { SalaSession.answerPlayback(request.requestId, true) } }) {
                Text(stringResource(Res.string.sala_accept))
            }
            TextButton(onClick = { scope.launch { SalaSession.answerPlayback(request.requestId, false) } }) {
                Text(stringResource(Res.string.sala_reject))
            }
        }
    }
}

@Composable
internal fun RoomNames(room: SalaSnapshot, onDone: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(room.title.orEmpty()) }
    var topic by rememberSaveable { mutableStateOf(room.topic.orEmpty()) }
    val scope = rememberCoroutineScope()
    Column(SALA_ROW, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NuvioInputField(title, { title = it.take(120) }, stringResource(Res.string.sala_room_name))
        NuvioInputField(topic, { topic = it.take(120) }, stringResource(Res.string.sala_room_topic))
        NuvioPrimaryButton(stringResource(Res.string.sala_save)) {
            scope.launch {
                SalaSession.setTitle(title)
                SalaSession.setTopic(topic)
                onDone()
            }
        }
    }
}

/** Titles travel with what they name; the one playing has already left the queue. */
internal fun SalaSnapshot.titleOf(media: SalaMedia): String =
    playback.meta?.title?.takeIf { it.isNotBlank() && media == playback.media }?.let { name ->
        if (media.season != null && media.episode != null) "$name · ${localizedSeasonEpisodeCode(media.season, media.episode)}" else name
    }
        ?: queue.firstOrNull { it.media == media }?.let { item ->
            item.title?.takeIf { it.isNotBlank() } ?: item.meta?.title?.takeIf { it.isNotBlank() }
        }
        ?: media.videoId?.let { "YouTube · $it" }
        ?: media.contentId.orEmpty().substringAfter(':')

/** Messages from others after [seen]. Nothing seen yet, or it left the history: no count rather than a wrong one. */
internal fun unreadChat(chat: List<SalaChatMessage>, seen: String?, me: String?): Int =
    if (seen == null || (seen.isNotEmpty() && chat.none { it.id == seen })) 0
    else chat.takeLastWhile { it.id != seen }.count { it.memberId != me }
