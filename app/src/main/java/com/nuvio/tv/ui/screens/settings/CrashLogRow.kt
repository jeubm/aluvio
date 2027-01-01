package com.nuvio.tv.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.diagnostics.CrashLog
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.theme.NuvioTheme

/** Only there after a crash. Shows the top of the trace, enough to photograph. */
@Composable
internal fun CrashLogRow() {
    val context = LocalContext.current
    val crash = remember { CrashLog.read(context) } ?: return
    var open by remember { mutableStateOf(false) }
    SettingsActionRow(title = stringResource(R.string.crash_log_title), subtitle = null, onClick = { open = true })
    if (open) NuvioDialog(onDismiss = { open = false }, title = stringResource(R.string.crash_log_title), width = 760.dp) {
        Text(crash.lineSequence().take(18).joinToString("\n"), color = NuvioTheme.colors.TextSecondary, fontSize = 10.sp)
    }
}
