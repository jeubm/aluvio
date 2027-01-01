package com.nuvio.tv.ui.screens.settings

import androidx.tv.material3.MaterialTheme
import android.content.Context
import android.content.Intent
import android.os.Process
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.backup.PhoneBackup
import com.nuvio.tv.core.diagnostics.CrashLog
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.core.server.DeviceIpAddress
import com.nuvio.tv.core.server.PhoneBackupServer
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.theme.NuvioTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class PhoneBackupViewModel @Inject constructor(private val profiles: ProfileManager) : ViewModel() {
    val profile: Int get() = profiles.activeProfileId.value
}

@Composable
internal fun PhoneBackupRow(modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(R.string.phone_backup_title),
        subtitle = stringResource(R.string.phone_backup_subtitle),
        modifier = modifier,
        onClick = { open = true },
    )
    if (open) PhoneBackupDialog { open = false }
}

/** The server lives only while this is on screen, and nothing is written until the TV says yes. */
@Composable
private fun PhoneBackupDialog(viewModel: PhoneBackupViewModel = hiltViewModel(), onClose: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val profile = remember { viewModel.profile }
    var received by remember { mutableStateOf<PhoneBackup.Contents?>(null) }
    var url by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    val pick = stringResource(R.string.phone_backup_pick)
    val sent = stringResource(R.string.phone_backup_sent)
    val invalid = stringResource(R.string.phone_backup_invalid)
    val saveCopy = stringResource(R.string.phone_backup_download)
    val saveErrors = stringResource(R.string.phone_backup_errors)

    DisposableEffect(Unit) {
        val server = DeviceIpAddress.get(context)?.let { ip ->
            val crash = CrashLog.read(context)
            val links = listOfNotNull(
                Triple("aluvio-tv-copia.json", saveCopy) { PhoneBackup.export(context, profile) },
                crash?.let { Triple("aluvio-tv-errores.txt", saveErrors) { it } },
            )
            PhoneBackupServer.start(pick, sent, invalid, links) { text ->
                runCatching { PhoneBackup.parse(text, profile) }.onSuccess { received = it }.isSuccess
            }?.also { url = "http://$ip:${it.listeningPort}${it.path}" }
        }
        failed = server == null
        onDispose { server?.stop() }
    }

    NuvioDialog(onDismiss = onClose, title = stringResource(R.string.phone_backup_title)) {
        val contents = received
        when {
            contents != null -> {
                Text(
                    stringResource(
                        R.string.phone_backup_confirm,
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(contents.createdAtMs)),
                    ),
                    color = NuvioTheme.colors.TextPrimary,
                )
                SettingsActionRow(
                    title = stringResource(R.string.phone_backup_apply),
                    subtitle = null,
                    onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching { PhoneBackup.apply(context, contents) }.getOrDefault(false)
                            }
                            if (ok) restart(context) else failed = true
                        }
                    },
                )
                if (failed) Text(invalid, color = NuvioTheme.colors.TextSecondary)
            }
            failed -> Text(stringResource(R.string.error_network_required), color = NuvioTheme.colors.TextSecondary)
            else -> url?.let { link ->
                val qr = remember(link) { QrCodeGenerator.generate(link, 420, margin = 1) }
                Image(qr.asImageBitmap(), contentDescription = link, modifier = Modifier.size(150.dp))
                Text(stringResource(R.string.phone_backup_scan), color = NuvioTheme.colors.TextSecondary)
                Text(link, color = NuvioTheme.colors.TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun restart(context: Context) {
    val launch = requireNotNull(context.packageManager.getLeanbackLaunchIntentForPackage(context.packageName)
        ?: context.packageManager.getLaunchIntentForPackage(context.packageName))
    context.startActivity(Intent.makeRestartActivityTask(launch.component))
    Process.killProcess(Process.myPid())
}
