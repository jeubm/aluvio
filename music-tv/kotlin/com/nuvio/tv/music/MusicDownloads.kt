/*
 * Nuvio One by zoga2o3-ops and contributors. Original source and history
 * https://github.com/zoga2o3-ops/Nuvio-One/blob/54951ad0aca957299fea1d38f13b76e08097ff60/app/src/main/java/com/nuvio/tv/music/MusicDownloads.kt
 * Adapted for Nuvio + IPTV on 2026-12-16. See MEDIA_CREDITS.md.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.tv.music

import android.content.Context
import com.music.bitchord.data.model.Song
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import java.util.Locale
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MusicDownloadStatus { QUEUED, DOWNLOADING, PAUSED, COMPLETE, FAILED }

data class MusicDownloadItem(
    val song: Song,
    val status: MusicDownloadStatus,
    val progress: Float,
    val bytes: Long,
    val totalBytes: Long,
    val failureReason: Int = 0,
) {
    val videoId: String get() = song.videoId
}

data class MusicDownloadsState(
    val items: List<MusicDownloadItem> = emptyList(),
    val starting: Map<String, Song> = emptyMap(),
    val paused: Boolean = false,
    val waitingForWifi: Boolean = false,
    val error: String? = null,
    /** Songs waiting for a download folder to be chosen (nothing is set yet): Music shows the folder picker. */
    val needsFolder: List<Song> = emptyList(),
) {
    val completed: List<MusicDownloadItem>
        get() = items.filter { it.status == MusicDownloadStatus.COMPLETE }
    val active: List<MusicDownloadItem>
        get() = items.filter {
            it.status == MusicDownloadStatus.DOWNLOADING ||
                it.status == MusicDownloadStatus.QUEUED ||
                it.status == MusicDownloadStatus.PAUSED
        }
    val failed: List<MusicDownloadItem>
        get() = items.filter { it.status == MusicDownloadStatus.FAILED }
    val busy: Boolean get() = active.isNotEmpty() || starting.isNotEmpty()
    val totalBytes: Long get() = completed.sumOf { it.totalBytes }

    fun entry(videoId: String): MusicDownloadItem? =
        items.firstOrNull { it.videoId == videoId }
}

/**
 * Offline downloads for the Music section.
 *
 * Media3 owns the download protocol and the cache; this object owns the bit the UI needs:
 * resolving a Music track to a downloadable stream, keeping the download metadata keyed by
 * video id, and handing playback the downloaded copy when one exists.
 */
/** Aluvio TV does not save songs: playback streams, and every download action does nothing. */
class MusicDownloadsStore internal constructor(private val library: MusicRuntime) {
    private val _state = MutableStateFlow(MusicDownloadsState())
    val state: StateFlow<MusicDownloadsState> = _state.asStateFlow()

    fun close() = Unit
    fun init(context: Context) = Unit
    fun cacheDataSourceFactory(upstream: DataSource.Factory): DataSource.Factory = upstream
    fun download(song: Song) = Unit
    fun folderAnswered(chosen: Boolean) = Unit
    fun downloadAll(songs: List<Song>) = Unit
    fun cancel(videoId: String) = Unit
    fun remove(videoId: String) = Unit
    fun retry(item: MusicDownloadItem) = Unit
    fun pauseAll() = Unit
    fun resumeAll() = Unit
    fun clearCompleted() = Unit
    fun downloadedSong(videoId: String): Song? = null
    fun downloadedMediaItem(song: Song): MediaItem? = null
    fun isDownloaded(videoId: String): Boolean = false
    suspend fun uploadableFiles(): List<Song> = emptyList()
    suspend fun savedFileItem(song: Song): MediaItem? = null
}

@Composable
internal fun formatDownloadBytes(bytes: Long): String {
    if (bytes <= 0L) return stringResource(R.string.music_p2_0_mb)
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var index = 0
    while (value >= 1000 && index < units.lastIndex) {
        value /= 1000.0
        index++
    }
    return if (index <= 1) {
        String.format(Locale.US, "%.0f %s", value, units[index])
    } else {
        String.format(Locale.US, "%.1f %s", value, units[index])
    }
}
