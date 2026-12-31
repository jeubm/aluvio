package com.nuvio.app.features.party.salas

import com.nuvio.app.features.media.MediaPages
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioInputField
import com.nuvio.app.core.ui.NuvioToastController
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ColumnScope.SalaQueueTab(state: SalaState, room: SalaSnapshot) {
    var link by rememberSaveable { mutableStateOf("") }
    var mystery by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var vetoed by remember { mutableStateOf(setOf<String>()) }
    val scope = rememberCoroutineScope()
    val invalid = stringResource(Res.string.sala_error_link)
    val addFailed = stringResource(Res.string.sala_error_add)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val me = room.members.firstOrNull { it.id == state.memberId }
    val manages = state.isHost || me?.role == "cohost"
    val activeVetoes = vetoed.filter { id -> room.queue.any { it.id == id } }.toSet()

    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        if (room.queue.isEmpty()) item {
            Text(stringResource(Res.string.sala_queue_empty), SALA_ROW, color = muted)
        }
        itemsIndexed(room.queue, key = { _, entry -> entry.id }) { index, entry ->
            Row(SALA_ROW, verticalAlignment = Alignment.CenterVertically) {
                val poster = entry.meta?.poster?.takeIf { it.isNotBlank() }
                if (poster != null && !mystery) {
                    AsyncImage(
                        model = poster,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.width(44.dp).height(66.dp).clip(RoundedCornerShape(6.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (mystery) stringResource(Res.string.sala_mystery_item, index + 1)
                        else (
                            entry.title?.takeIf { it.isNotBlank() }
                                ?: entry.meta?.title?.takeIf { it.isNotBlank() }
                                ?: room.titleOf(entry.media)
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    room.members.firstOrNull { it.id == entry.addedBy }?.let {
                        Text(stringResource(Res.string.sala_added_by, it.name), style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { scope.launch { SalaSession.vote(entry.id, true) } }) {
                            Icon(Icons.Rounded.ThumbUp, stringResource(Res.string.sala_vote_up))
                        }
                        Text("${entry.votes.up}")
                        IconButton(onClick = { scope.launch { SalaSession.vote(entry.id, false) } }) {
                            Icon(Icons.Rounded.ThumbDown, stringResource(Res.string.sala_vote_down))
                        }
                        Text("${entry.votes.down}")
                    }
                    if (state.canControl) {
                        TextButton(onClick = {
                            vetoed = if (entry.id in vetoed) vetoed - entry.id else vetoed + entry.id
                        }) {
                            Text(stringResource(if (entry.id in activeVetoes) Res.string.sala_veto_off else Res.string.sala_veto))
                        }
                    }
                }
                if (state.canControl || manages) {
                    Column {
                        if (index > 0) IconButton(onClick = { scope.launch { SalaSession.moveInQueue(entry.id, index - 1) } }) {
                            Icon(Icons.Rounded.KeyboardArrowUp, stringResource(Res.string.sala_move_up))
                        }
                        if (index < room.queue.lastIndex) IconButton(onClick = { scope.launch { SalaSession.moveInQueue(entry.id, index + 1) } }) {
                            Icon(Icons.Rounded.KeyboardArrowDown, stringResource(Res.string.sala_move_down))
                        }
                    }
                    IconButton(onClick = { scope.launch { SalaSession.removeFromQueue(entry.id) } }) {
                        Icon(Icons.Rounded.Close, stringResource(Res.string.sala_remove))
                    }
                }
            }
        }
        item {
            Toggle(Res.string.sala_mystery, mystery) { mystery = it }
            if (manages) {
                Toggle(Res.string.sala_sort_votes, room.sortByVotes) { scope.launch { SalaSession.setOption("sortByVotes", it) } }
                Toggle(Res.string.sala_loop, room.loop) { scope.launch { SalaSession.setOption("loop", it) } }
                Toggle(Res.string.sala_auto_next, room.autoNext) { scope.launch { SalaSession.setOption("autoNext", it) } }
            }
        }
    }
    if (!state.canControl && !manages) return
    if (room.queue.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { scope.launch { SalaSession.next() } }) { Text(stringResource(Res.string.sala_next)) }
            TextButton(
                enabled = room.queue.any { it.id !in activeVetoes },
                onClick = { scope.launch { SalaSession.roulette(activeVetoes.toList()) } },
            ) { Text(stringResource(Res.string.sala_roulette)) }
        }
    }
    TextButton(onClick = { searching = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
        Text(stringResource(Res.string.sala_search_action))
    }
    if (searching) SalaQueueSearchDialog { searching = false }
    if (MediaPages.content != null) Row(Modifier.padding(horizontal = 8.dp)) {
        TextButton(onClick = { SalaActions.browseFor(video = false) }) { Text(stringResource(Res.string.sala_add_song)) }
        TextButton(onClick = { SalaActions.browseFor(video = true) }) { Text(stringResource(Res.string.sala_add_youtube)) }
    }
    Row(SALA_ROW, verticalAlignment = Alignment.CenterVertically) {
        NuvioInputField(link, { link = it }, stringResource(Res.string.sala_youtube_link), Modifier.weight(1f))
        IconButton(
            enabled = link.isNotBlank(),
            onClick = {
                val videoId = youtubeIdOf(link)
                if (videoId == null) NuvioToastController.show(invalid)
                else scope.launch {
                    val error = SalaSession.enqueue(SalaMedia(kind = "youtube", videoId = videoId), "YouTube · $videoId")
                    if (error == null) link = "" else NuvioToastController.show(addFailed)
                }
            },
        ) { Icon(Icons.Rounded.Add, stringResource(Res.string.sala_add)) }
    }
}

@Composable
private fun Toggle(label: org.jetbrains.compose.resources.StringResource, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(SALA_ROW, verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
