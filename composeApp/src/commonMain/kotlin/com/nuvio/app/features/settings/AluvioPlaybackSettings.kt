package com.nuvio.app.features.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.player.AluvioPlayback
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_seek_seconds
import nuvio.composeapp.generated.resources.settings_seek_seconds_description
import nuvio.composeapp.generated.resources.settings_seek_seconds_value
import nuvio.composeapp.generated.resources.settings_show_end_time
import nuvio.composeapp.generated.resources.settings_show_end_time_description
import org.jetbrains.compose.resources.stringResource

/** Skip length and end time, under Settings › Playback. */
@Composable
internal fun AluvioPlaybackSettings(isTablet: Boolean) {
    val options by AluvioPlayback.state.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = if (isTablet) 18.dp else 12.dp)) {
        SettingsGroup(isTablet = isTablet) {
            SettingsNavigationRow(
                title = stringResource(Res.string.settings_seek_seconds),
                description = stringResource(Res.string.settings_seek_seconds_description),
                isTablet = isTablet,
                trailingContent = {
                    Text(
                        text = stringResource(Res.string.settings_seek_seconds_value, options.seekSeconds),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.nuvio.colors.textSecondary,
                    )
                },
                onClick = { choosing = true },
            )
            SettingsGroupDivider(isTablet = isTablet)
            SettingsSwitchRow(
                title = stringResource(Res.string.settings_show_end_time),
                description = stringResource(Res.string.settings_show_end_time_description),
                checked = options.showEndTime,
                isTablet = isTablet,
                onCheckedChange = AluvioPlayback::setShowEndTime,
            )
        }
    }
    if (choosing) {
        SettingsChoiceDialog(
            title = stringResource(Res.string.settings_seek_seconds),
            options = AluvioPlayback.seekChoices,
            selected = options.seekSeconds,
            label = { stringResource(Res.string.settings_seek_seconds_value, it) },
            onSelect = {
                AluvioPlayback.setSeekSeconds(it)
                choosing = false
            },
            onDismiss = { choosing = false },
        )
    }
}
