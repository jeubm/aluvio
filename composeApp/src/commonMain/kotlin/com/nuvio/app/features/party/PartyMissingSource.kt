package com.nuvio.app.features.party

import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioPanel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.party.salas.SalaSession
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.sala_link_ask
import nuvio.composeapp.generated.resources.sala_link_sent
import nuvio.composeapp.generated.resources.sala_link_failed
import nuvio.composeapp.generated.resources.sala_missing_chat
import nuvio.composeapp.generated.resources.sala_missing_message
import nuvio.composeapp.generated.resources.sala_missing_other
import nuvio.composeapp.generated.resources.sala_missing_title
import org.jetbrains.compose.resources.stringResource

/** S-33: a guest whose addons do not have the host's source chooses what to do, once per video. */
@Composable
internal fun PartyMissingSource(contentKey: String, title: String, host: String, visible: Boolean, onChatOnly: () -> Unit) {
    var answered by rememberSaveable(contentKey) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (!visible || answered) return
    val sent = stringResource(Res.string.sala_link_sent, host)
    val failed = stringResource(Res.string.sala_link_failed)
    AlertDialog(
        modifier = Modifier.nuvioPanel(AlertDialogDefaults.shape, MaterialTheme.nuvio.colors.surfaceDialog),
        containerColor = Color.Transparent,
        onDismissRequest = { answered = true },
        title = { Text(stringResource(Res.string.sala_missing_title, title)) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.sala_missing_message, host))
                NuvioPrimaryButton(stringResource(Res.string.sala_missing_other)) { answered = true }
                NuvioPrimaryButton(stringResource(Res.string.sala_link_ask, host)) {
                    answered = true
                    // The toast outlives this dialog, so it does not depend on its scope surviving the answer.
                    scope.launch { NuvioToastController.show(if (SalaSession.askLink() == null) sent else failed) }
                }
                TextButton(onClick = { answered = true; onChatOnly() }) { Text(stringResource(Res.string.sala_missing_chat)) }
            }
        },
        confirmButton = {},
    )
}
