package com.nuvio.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.ui.NuvioToastController
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** A backup file that was read and validated, waiting for the user to confirm. */
internal class BackupPreview(val fileName: String, val created: String, val restore: () -> Boolean)

internal class BackupActions(val lastSaved: String?, val save: () -> Unit, val pick: () -> Unit)

/** [onPicked] receives null when the chosen file is not a readable Aluvio backup. */
@Composable
internal expect fun rememberBackupActions(
    onSaved: (Boolean) -> Unit,
    onPicked: (BackupPreview?) -> Unit,
): BackupActions

internal fun LazyListScope.localBackupSettingsContent(isTablet: Boolean) {
    item { LocalBackupContent(isTablet) }
}

@Composable
private fun LocalBackupContent(isTablet: Boolean) {
    var preview by remember { mutableStateOf<BackupPreview?>(null) }
    val saved = stringResource(Res.string.backup_saved)
    val saveFailed = stringResource(Res.string.backup_save_failed)
    val invalid = stringResource(Res.string.backup_invalid)
    val restoreFailed = stringResource(Res.string.backup_restore_failed)
    val actions = rememberBackupActions(
        onSaved = { ok -> NuvioToastController.show(if (ok) saved else saveFailed) },
        onPicked = { picked -> if (picked == null) NuvioToastController.show(invalid) else preview = picked },
    )

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsGroup(isTablet = isTablet) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.backup_intro), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = actions.save, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.backup_save))
                }
                OutlinedButton(onClick = actions.pick, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.backup_restore))
                }
                actions.lastSaved?.let {
                    Text(
                        stringResource(Res.string.backup_last, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
        }
        SettingsSection(title = stringResource(Res.string.backup_section_included), isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                BackupLine(Icons.Default.Check, Res.string.backup_app_title, Res.string.backup_app_description)
                BackupLine(Icons.Default.Check, Res.string.backup_saved_title, Res.string.backup_saved_description)
                BackupLine(Icons.Default.Check, Res.string.backup_media_title, Res.string.backup_media_description)
                BackupLine(Icons.Default.Check, Res.string.backup_salas_title, Res.string.backup_salas_description)
            }
        }
        SettingsSection(title = stringResource(Res.string.backup_section_excluded), isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                BackupLine(Icons.Default.Close, Res.string.backup_excluded_title, Res.string.backup_excluded_description)
            }
        }
    }

    val pending = preview
    NuvioStatusModal(
        isVisible = pending != null,
        title = stringResource(Res.string.backup_confirm_title),
        message = pending?.let { stringResource(Res.string.backup_confirm_message, it.fileName, it.created) }.orEmpty(),
        confirmText = stringResource(Res.string.backup_restore),
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            preview = null
            // On success the app restarts and never returns here.
            if (pending?.restore?.invoke() == false) NuvioToastController.show(restoreFailed)
        },
        onDismiss = { preview = null },
    )
}

@Composable
private fun BackupLine(
    icon: ImageVector,
    title: org.jetbrains.compose.resources.StringResource,
    description: org.jetbrains.compose.resources.StringResource,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
