package com.nuvio.app.features.party.salas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.sala_cancel
import nuvio.composeapp.generated.resources.sala_emoji_picker
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SalaEmojiPicker(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val catalog by produceState<List<SalaEmojiEntry>?>(null) { value = loadSalaEmojiCatalog() }
    DialogSurface(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.sala_emoji_picker),
    ) {
        val entries = catalog
        if (entries == null) {
            Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                NuvioLoadingIndicator()
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 42.dp),
                modifier = Modifier.fillMaxWidth().height(300.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(entries, key = { it.text }) { entry ->
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onPick(entry.text) },
                        contentAlignment = Alignment.Center,
                    ) {
                        SalaEmojiGlyph(entry, Modifier.size(28.dp))
                    }
                }
            }
        }
        DialogButtons {
            DialogButton(
                text = stringResource(Res.string.sala_cancel),
                onClick = onDismiss,
            )
        }
    }
}
