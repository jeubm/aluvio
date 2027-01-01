package com.nuvio.tv.ui.screens.party

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.theme.aluvioPanel
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.party.SalaSession
import com.nuvio.tv.ui.screens.settings.SettingsActionRow
import com.nuvio.tv.ui.screens.settings.SettingsToggleRow
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.launch

/** The room's queue on the right side: OK votes; each item opens into play now, veto and remove. */
@Composable
internal fun SalaQueuePanel(onClose: () -> Unit) {
    val state by SalaSession.state.collectAsStateWithLifecycle()
    val room = state.room ?: return
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf<String?>(null) }
    var vetoed by remember { mutableStateOf(setOf<String>()) }
    // Only hides it on this screen, like on the phone.
    var mystery by rememberSaveable { mutableStateOf(false) }
    val isHost = room.hostId == state.memberId
    val manages = isHost || room.members.firstOrNull { it.id == state.memberId }?.role == "cohost"
    val controls = manages || room.controlMode != "host"
    val vetoes = vetoed.filter { id -> room.queue.any { it.id == id } }

    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusAfterFrames() }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), Alignment.CenterEnd) {
            Column(
                Modifier.fillMaxHeight().padding(16.dp).width(380.dp)
                    .clip(RoundedCornerShape(16.dp)).aluvioPanel(NuvioTheme.colors.BackgroundCard).padding(16.dp)
                    // The remote starts on the first row.
                    .focusRequester(first).focusGroup(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.sala_queue_title, room.queue.size),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    color = NuvioTheme.colors.TextPrimary,
                )
                LocalSalaSearch.current?.let { search ->
                    SettingsActionRow(
                        title = stringResource(R.string.sala_search), subtitle = null,
                        onClick = { onClose(); search() },
                    )
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (room.queue.isEmpty()) item {
                        SettingsActionRow(title = stringResource(R.string.sala_queue_empty), subtitle = null, onClick = onClose)
                    }
                    itemsIndexed(room.queue, key = { _, it -> it.id }) { index, entry ->
                        val who = room.members.firstOrNull { it.id == entry.addedBy }?.name
                        Column {
                            SettingsActionRow(
                                title = if (mystery) stringResource(R.string.sala_mystery_item) else entry.drawTitle(),
                                subtitle = who?.let { stringResource(R.string.sala_queue_added_by, it) },
                                value = (if (entry.id in vetoes) "🚫 " else "") + "▲ ${entry.votes.up}",
                                onClick = { open = if (open == entry.id) null else entry.id },
                            )
                            if (open == entry.id) Column(Modifier.padding(start = 16.dp)) {
                                SettingsActionRow(
                                    title = stringResource(R.string.sala_queue_vote), subtitle = null,
                                    onClick = { scope.launch { SalaSession.vote(entry.id) } },
                                )
                                if (controls) {
                                    SettingsActionRow(
                                        title = stringResource(R.string.sala_queue_play), subtitle = null,
                                        onClick = { scope.launch { SalaSession.playNow(entry.id) }; onClose() },
                                    )
                                    // Sorting by votes would undo a manual move.
                                    if (!room.sortByVotes && index > 0) SettingsActionRow(
                                        title = stringResource(R.string.sala_queue_up), subtitle = null,
                                        onClick = { scope.launch { SalaSession.moveInQueue(entry.id, index - 1) } },
                                    )
                                    if (!room.sortByVotes && index < room.queue.lastIndex) SettingsActionRow(
                                        title = stringResource(R.string.sala_queue_down), subtitle = null,
                                        onClick = { scope.launch { SalaSession.moveInQueue(entry.id, index + 1) } },
                                    )
                                    SettingsActionRow(
                                        title = stringResource(if (entry.id in vetoes) R.string.sala_queue_unveto else R.string.sala_queue_veto),
                                        subtitle = null,
                                        onClick = { vetoed = if (entry.id in vetoed) vetoed - entry.id else vetoed + entry.id },
                                    )
                                    SettingsActionRow(
                                        title = stringResource(R.string.sala_queue_remove), subtitle = null,
                                        onClick = { scope.launch { SalaSession.removeFromQueue(entry.id) } },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SettingsToggleRow(
                                title = stringResource(R.string.sala_mystery), subtitle = null, checked = mystery,
                                onToggle = { mystery = !mystery },
                            )
                            if (controls && room.queue.size > vetoes.size) {
                                SettingsActionRow(
                                    title = stringResource(R.string.sala_queue_roulette), subtitle = null,
                                    onClick = { scope.launch { SalaSession.roulette(vetoes) }; onClose() },
                                )
                            }
                            if (manages) {
                                SettingsToggleRow(
                                    title = stringResource(R.string.sala_queue_sort), subtitle = null, checked = room.sortByVotes,
                                    onToggle = { scope.launch { SalaSession.setOption("sortByVotes", !room.sortByVotes) } },
                                )
                                SettingsToggleRow(
                                    title = stringResource(R.string.sala_loop), subtitle = null, checked = room.loop,
                                    onToggle = { scope.launch { SalaSession.setOption("loop", !room.loop) } },
                                )
                                SettingsToggleRow(
                                    title = stringResource(R.string.sala_auto_next), subtitle = null, checked = room.autoNext,
                                    onToggle = { scope.launch { SalaSession.setOption("autoNext", !room.autoNext) } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
