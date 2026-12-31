package com.nuvio.app.features.party.salas

import com.nuvio.app.core.ui.Menu
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioToastController
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Asks for the microphone and joins; null where voice is not available. */
@Composable
internal fun rememberJoinVoice(): (() -> Unit)? {
    val askMicrophone = SalaVoice.microphone ?: return null
    val failed = stringResource(Res.string.sala_voice_failed)
    val denied = stringResource(Res.string.sala_voice_denied)
    return askMicrophone { granted ->
        if (granted) {
            SalaVoice.join { NuvioToastController.show(failed) }
        } else {
            NuvioToastController.show(denied)
        }
    }
}

/** Join, mute, push to talk and each person's volume. */
@Composable
internal fun SalaVoiceBar(room: SalaSnapshot, myId: String?) {
    val ask = rememberJoinVoice() ?: return
    val voice by SalaVoice.state.collectAsStateWithLifecycle()
    val talking = room.members.filter { it.voice && it.id != myId }
    // With nobody talking, the microphone next to the message box is enough.
    if (!voice.joined && talking.isEmpty()) return
    Row(
        SALA_ROW.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!voice.joined) {
            FilledTonalButton(onClick = ask, enabled = !voice.joining) {
                Icon(Icons.Rounded.Mic, null)
                Text(
                    if (talking.isEmpty()) stringResource(Res.string.sala_voice_join)
                    else stringResource(Res.string.sala_voice_join_count, talking.size),
                    Modifier.padding(start = 8.dp),
                )
            }
        } else {
            if (voice.pushToTalk) {
                Surface(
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
                    Text(stringResource(Res.string.sala_voice_hold), Modifier.padding(horizontal = 24.dp, vertical = 10.dp))
                }
            } else {
                IconButton(onClick = { SalaVoice.setMuted(!voice.muted) }) {
                    Icon(
                        if (voice.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        stringResource(if (voice.muted) Res.string.sala_voice_unmute else Res.string.sala_voice_mute),
                    )
                }
            }
            FilterChip(
                selected = voice.pushToTalk,
                onClick = { SalaVoice.setPushToTalk(!voice.pushToTalk) },
                label = { Text(stringResource(Res.string.sala_voice_ptt)) },
            )
            IconButton(onClick = SalaVoice::leave) {
                Icon(Icons.Rounded.CallEnd, stringResource(Res.string.sala_voice_leave), tint = MaterialTheme.colorScheme.error)
            }
            talking.forEach { member ->
                var open by remember(member.id) { mutableStateOf(false) }
                val volume = voice.volumes[member.id] ?: 1f
                Box {
                    AssistChip(
                        onClick = { open = true },
                        label = { Text(member.name) },
                        leadingIcon = { Icon(if (member.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, null) },
                    )
                    Menu(expanded = open, onDismissRequest = { open = false }) {
                        Slider(volume, { SalaVoice.setVolume(member.id, it) }, Modifier.width(200.dp).padding(horizontal = 16.dp))
                        TextButton(onClick = { SalaVoice.setVolume(member.id, if (volume == 0f) 1f else 0f) }) {
                            Text(stringResource(if (volume == 0f) Res.string.sala_voice_unmute else Res.string.sala_voice_mute))
                        }
                    }
                }
            }
        }
    }
}

/** Mute and hang up while a call is on and neither the room screen nor its button is showing. */
@Composable
internal fun SalaCallPill(modifier: Modifier = Modifier) {
    val voice by SalaVoice.state.collectAsStateWithLifecycle()
    if (!voice.joined || salaBubbleShowing) return
    Surface(modifier.padding(8.dp), shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp, shadowElevation = 4.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { SalaVoice.setMuted(!voice.muted) }) {
                Icon(
                    if (voice.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    stringResource(if (voice.muted) Res.string.sala_voice_unmute else Res.string.sala_voice_mute),
                )
            }
            IconButton(onClick = SalaVoice::leave) {
                Icon(Icons.Rounded.CallEnd, stringResource(Res.string.sala_voice_leave), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}
