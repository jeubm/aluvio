/*
 * Copyright (C) 2026 homelessbrian
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.nuvio.tv.music

import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Icon
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.nuvio.tv.R
import com.nuvio.tv.livetv.mui.Mui
import com.nuvio.tv.livetv.mui.MuiActionRound
import com.nuvio.tv.livetv.mui.MuiConfirmDialog
import com.nuvio.tv.livetv.mui.MuiDialogButtons
import com.nuvio.tv.livetv.mui.MuiDialogFrame
import com.nuvio.tv.livetv.mui.MuiFocusBox
import com.nuvio.tv.livetv.mui.MuiPill
import com.nuvio.tv.livetv.mui.MuiProgress
import com.nuvio.tv.livetv.mui.MuiText
import com.nuvio.tv.livetv.mui.muiGlowPadding
import com.nuvio.tv.livetv.mui.muiGlowRoom
import com.nuvio.tv.livetv.mui.muiTakeFocus
import com.nuvio.tv.youtube.NuTubeSheet
import com.nuvio.tv.youtube.NuTubeSheetRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "Mark everything from <show>?": this one alone, or the whole show (its new episodes too). */
@Composable
internal fun MarkPodcastDialog(song: Song, podcast: Boolean, known: Collection<String>, onClose: () -> Unit) {
    val one = remember { FocusRequester() }
    fun mark(all: Boolean) {
        MusicPodcasts.mark(song, podcast, wholeShow = all, known = known)
        onClose()
    }
    LaunchedEffect(Unit) { muiTakeFocus(one) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        MuiDialogFrame(
            title = stringResource(R.string.pod_mark_all_title, MusicPodcasts.showOf(song)),
            subtitle = if (known.size > 1) stringResource(R.string.pod_mark_all_count, known.size) else stringResource(R.string.pod_mark_all_new),
            onClose = onClose,
        ) {
            MuiDialogButtons {
                MuiPill(stringResource(R.string.pod_only_this), selected = false, requester = one, onClick = { mark(false) })
                MuiPill(stringResource(R.string.pod_whole_show), selected = true, onClick = { mark(true) })
            }
        }
    }
}

/**
 * The podcast rows of a song's menu: Play from start, Mark as played, and Mark as podcast (or as music).
 * [onAsk] opens [MarkPodcastDialog]; a song with no show is marked right away.
 */
@Composable
internal fun PodcastMenuRows(
    song: Song,
    onPlay: () -> Unit,
    onAsk: (podcast: Boolean) -> Unit,
    onClose: () -> Unit,
    /** Takes the highlight when nothing stands above these rows. */
    requester: FocusRequester? = null,
    canPlay: Boolean = true,
) {
    val pods by MusicPodcasts.state.collectAsState()
    val podcast = pods.isPodcast(song)
    if (podcast) {
        val played = pods.played(song.videoId)
        if (pods.started(song.videoId) != null && canPlay) NuTubeSheetRow(stringResource(R.string.pod_play_from_start), onClick = {
            onClose()
            MusicPodcasts.forget(song.videoId)
            onPlay()
        })
        NuTubeSheetRow(stringResource(if (played) R.string.pod_mark_unplayed else R.string.pod_mark_played), onClick = {
            MusicPodcasts.setPlayed(song.videoId, !played)
            onClose()
        })
    }
    NuTubeSheetRow(
        stringResource(if (podcast) R.string.pod_mark_music else R.string.pod_mark_podcast),
        value = if (podcast) null else stringResource(R.string.pod_mark_podcast_sub),
        requester = requester,
        onClick = {
            if (MusicPodcasts.showOf(song).isNotEmpty()) onAsk(!podcast)
            else {
                MusicPodcasts.mark(song, !podcast, wholeShow = false)
                onClose()
            }
        },
    )
}


/** "37 min left", "Played", or the episode's length. */
@Composable
internal fun podcastLine(pods: MusicPodcasts.State, song: Song): String {
    val spot = pods.started(song.videoId)
    return when {
        pods.played(song.videoId) -> stringResource(R.string.pod_played)
        spot != null && spot.durationMs > 0L -> stringResource(R.string.pod_min_left, spot.minutesLeft)
        else -> song.durationText.orEmpty()
    }
}

