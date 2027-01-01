package com.nuvio.tv.mediaextras

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.ui.screens.settings.SettingsDetailHeader
import com.nuvio.tv.ui.screens.settings.SettingsGroupCard
import com.nuvio.tv.ui.screens.settings.SettingsToggleRow
import com.nuvio.tv.ui.theme.NuvioTheme

@Composable
internal fun YouTubeSettingsCategory(initialFocusRequester: FocusRequester?) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { MediaPrefs.load(context) }
    val s = MediaPrefs.settings
    NuTubeSettingsInline(
        enabled = s.videosEnabled,
        onEnabledChange = { MediaPrefs.save(context, s.copy(videosEnabled = !s.videosEnabled)) },
        initialFocusRequester = initialFocusRequester,
    )
}

@Composable
internal fun MusicSettingsCategory(initialFocusRequester: FocusRequester?) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { MediaPrefs.load(context) }
    val s = MediaPrefs.settings
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md),
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.media_music_enabled),
            subtitle = stringResource(R.string.media_music_hint),
        )
        SettingsGroupCard {
            SettingsToggleRow(
                title = stringResource(R.string.media_music_enabled),
                subtitle = stringResource(R.string.media_music_hint),
                checked = s.musicEnabled,
                onToggle = { MediaPrefs.save(context, s.copy(musicEnabled = !s.musicEnabled)) },
                modifier = initialFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier,
            )
            if (s.musicEnabled) {
                SettingsToggleRow(
                    title = stringResource(R.string.media_music_while_browsing),
                    subtitle = stringResource(R.string.media_browse_hint),
                    checked = s.musicWhileBrowsing,
                    onToggle = { MediaPrefs.save(context, s.copy(musicWhileBrowsing = !s.musicWhileBrowsing)) },
                )
                SettingsToggleRow(
                    title = stringResource(R.string.media_music_background_play),
                    subtitle = stringResource(R.string.media_music_background_play_hint),
                    checked = s.musicBackgroundPlay,
                    onToggle = { MediaPrefs.save(context, s.copy(musicBackgroundPlay = !s.musicBackgroundPlay)) },
                )
            }
        }
    }
}
