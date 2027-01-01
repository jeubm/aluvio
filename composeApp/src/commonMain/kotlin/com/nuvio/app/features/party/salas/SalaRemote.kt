package com.nuvio.app.features.party.salas

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.nuvioAmbientBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

private val REACTIONS = listOf("❤️", "😂", "😮", "😢", "👏", "🔥")
private val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

/** The phone while the TV plays: playback, queue, reactions, keyboard and hold-to-talk. */
@Composable
internal fun SalaRemote(state: SalaState, tv: String) {
    val room = state.room
    val gone = room == null || room.members.none { it.id == tv }
    LaunchedEffect(gone) { if (gone) SalaVoice.remoteOf = null }
    if (room == null || gone) return

    val scope = rememberCoroutineScope()
    val voice by SalaVoice.state.collectAsState()
    val playback = room.playback
    // The TV names us cohost when it pairs; a cohost runs the room even in host-only mode.
    val control = state.canControl || room.members.any { it.id == state.memberId && it.role == "cohost" }
    var notice by remember { mutableStateOf<String?>(null) }
    val asked = stringResource(Res.string.sala_remote_asked)
    val failed = stringResource(Res.string.sala_remote_failed)
    fun command(done: String? = null, action: suspend () -> String?) {
        scope.launch { notice = if (action() == null) done else failed }
    }
    fun toggle() = command(asked.takeUnless { control }) {
        when {
            !control -> SalaSession.requestPlayback(if (playback.playing) "pause" else "play")
            playback.playing -> SalaSession.pause()
            else -> SalaSession.play()
        }
    }
    fun seek(positionMs: Long) = command(asked.takeUnless { control }) {
        if (control) SalaSession.seek(positionMs) else SalaSession.requestPlayback("seek", positionMs)
    }

    var position by remember { mutableStateOf(0L) }
    var dragged by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(playback) {
        while (true) {
            position = playback.positionAt(SalaSession.nowMs())
            delay(500)
        }
    }

    PlatformBackHandler(enabled = true) { SalaVoice.remoteOf = null }
    Surface(Modifier.fillMaxSize().zIndex(18f), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().nuvioAmbientBackground().statusBarsPadding().navigationBarsPadding().imePadding()
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.sala_remote_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = { SalaVoice.remoteOf = null }) {
                    Icon(Icons.Rounded.Close, stringResource(Res.string.action_close))
                }
            }
            val media = playback.media
            Text(
                playback.meta?.title ?: stringResource(Res.string.sala_remote_nothing),
                style = MaterialTheme.typography.headlineSmall,
            )
            playback.meta?.episodeTitle?.let { Text(it) }
            if (media != null) {
                playback.durationMs?.takeIf { it > 0 }?.let { duration ->
                    Slider(
                        value = dragged ?: (position.toFloat() / duration).coerceIn(0f, 1f),
                        onValueChange = { dragged = it },
                        onValueChangeFinished = {
                            dragged?.let { seek((it * duration).toLong()) }
                            dragged = null
                        },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(clockText(position))
                        Text(clockText(duration))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { seek(position - 10_000) }) {
                        Icon(Icons.Rounded.Replay10, stringResource(Res.string.sala_remote_back))
                    }
                    FilledIconButton(onClick = ::toggle) {
                        Icon(
                            if (playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            stringResource(if (playback.playing) Res.string.sala_remote_pause else Res.string.sala_remote_play),
                        )
                    }
                    IconButton(onClick = { seek(position + 10_000) }) {
                        Icon(Icons.Rounded.Forward10, stringResource(Res.string.sala_remote_forward))
                    }
                }
                if (control) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SPEEDS.forEach { speed ->
                        FilterChip(
                            selected = playback.rate == speed,
                            onClick = { command { SalaSession.setRate(speed) } },
                            label = { Text("${speed.toString().removeSuffix(".0")}×") },
                        )
                    }
                }
            }
            notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (room.queue.isNotEmpty()) {
                if (control) TextButton(onClick = { command { SalaSession.next() } }) {
                    Text(stringResource(Res.string.sala_remote_next))
                }
                room.queue.take(10).forEach { item ->
                    Text(item.title ?: item.meta?.title.orEmpty(), Modifier.fillMaxWidth())
                }
            }
            state.chat.takeLast(5).forEach { message ->
                Column(Modifier.fillMaxWidth()) {
                    Text(message.memberName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    SalaText(message.text)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                REACTIONS.forEach { emoji ->
                    TextButton(onClick = { command { SalaSession.sendChat(emoji) } }) {
                        Text(emoji, style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }
            var text by remember { mutableStateOf("") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(500) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(Res.string.sala_remote_write)) },
                )
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = {
                        val message = text.trim()
                        scope.launch {
                            if (SalaSession.sendChat(message) == null) text = "" else notice = failed
                        }
                    },
                ) { Text(stringResource(Res.string.sala_remote_send)) }
            }
            if (voice.joined) Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = if (voice.muted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primary,
                modifier = Modifier.pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        SalaVoice.setMuted(false)
                        tryAwaitRelease()
                        SalaVoice.setMuted(true)
                    })
                },
            ) {
                Text(stringResource(Res.string.sala_voice_hold), Modifier.padding(horizontal = 32.dp, vertical = 16.dp))
            }
        }
    }
}

private fun clockText(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    val tail = "${(seconds / 60 % 60).toString().padStart(2, '0')}:${(seconds % 60).toString().padStart(2, '0')}"
    return if (seconds >= 3600) "${seconds / 3600}:$tail" else tail
}
