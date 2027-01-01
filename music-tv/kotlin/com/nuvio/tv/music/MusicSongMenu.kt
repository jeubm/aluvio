/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.tv.music

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.bitchord.data.model.Song
import com.nuvio.tv.R
import com.nuvio.tv.youtube.NuTubeSheet
import com.nuvio.tv.youtube.NuTubeSheetRow

/**
 * Hold OK on a song: Play, Download (or where its download is), and where songs are saved. A side menu like
 * NuTube's, in the app's theme. Downloaded songs show in Music › Local.
 */
@Composable
internal fun MusicSongMenu(song: Song, onPlay: () -> Unit, onClose: () -> Unit) {
    val downloads by MusicDownloads.state.collectAsState()
    var ask by remember { mutableStateOf<Boolean?>(null) }
    ask?.let { podcast ->
        val known = downloads.items.filter { MusicPodcasts.showKey(it.song) == MusicPodcasts.showKey(song) }.map { it.videoId }
        MarkPodcastDialog(song, podcast, known, onClose)
        return
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        NuTubeSheet(
            title = song.title,
            subtitle = listOfNotNull(song.artist.takeIf { it.isNotBlank() }, song.albumName?.takeIf { it.isNotBlank() }).joinToString(" · "),
            onClose = onClose,
        ) { first ->
            NuTubeSheetRow(stringResource(R.string.iptv_od_play), requester = first, onClick = { onClose(); onPlay() })
            NuTubeSheetRow(stringResource(R.string.music_play_next), onClick = { onClose(); MusicPlayer.playNext(song) })
            PodcastMenuRows(song, onPlay = onPlay, onAsk = { ask = it }, onClose = onClose)
        }
    }
}
