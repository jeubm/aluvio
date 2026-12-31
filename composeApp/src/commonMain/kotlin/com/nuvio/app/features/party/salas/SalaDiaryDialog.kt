package com.nuvio.app.features.party.salas

import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.ui.graphics.Color
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioPanel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioInputField
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SalaDiaryDialog(onDismiss: () -> Unit) {
    var entries by remember { mutableStateOf(SalaDiary.list()) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    AlertDialog(
        modifier = Modifier.nuvioPanel(AlertDialogDefaults.shape, MaterialTheme.nuvio.colors.surfaceDialog),
        containerColor = Color.Transparent,
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.sala_diary_close)) } },
        title = { Text(stringResource(Res.string.sala_diary_title)) },
        text = {
            if (entries.isEmpty()) {
                Text(stringResource(Res.string.sala_diary_empty), color = muted)
            } else {
                LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(entries, key = { it.id }) { entry ->
                        var note by remember(entry.id) { mutableStateOf(entry.note) }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val poster = entry.poster
                                if (poster != null) {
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
                                        entry.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(SalaDiary.date(entry.watchedAtMs), style = MaterialTheme.typography.bodySmall, color = muted)
                                    if (entry.people.isNotBlank()) {
                                        Text(
                                            stringResource(Res.string.sala_diary_with, entry.people),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                (1..5).forEach { star ->
                                    IconButton(
                                        onClick = {
                                            val stars = if (entry.stars == star) 0 else star
                                            entries = SalaDiary.edit(entry.id, stars, entry.note)
                                        },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (star <= entry.stars) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                            contentDescription = null,
                                            tint = if (star <= entry.stars) MaterialTheme.colorScheme.primary else muted,
                                        )
                                    }
                                }
                            }
                            NuvioInputField(
                                value = note,
                                onValueChange = { value ->
                                    note = value
                                    entries = SalaDiary.edit(entry.id, entry.stars, value)
                                },
                                placeholder = stringResource(Res.string.sala_diary_note),
                            )
                        }
                    }
                }
            }
        },
    )
}
