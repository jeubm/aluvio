package com.nuvio.app.features.settings

import androidx.compose.runtime.Composable

// Aluvio ships Android only.
@Composable
internal actual fun rememberBackupActions(
    onSaved: (Boolean) -> Unit,
    onPicked: (BackupPreview?) -> Unit,
): BackupActions = BackupActions(lastSaved = null, save = { onSaved(false) }, pick = { onPicked(null) })
