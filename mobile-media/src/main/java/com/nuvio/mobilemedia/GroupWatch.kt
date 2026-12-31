package com.nuvio.mobilemedia

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.res.stringResource
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow

/** What the app's watch-together rooms need from the YouTube page; this module knows nothing about rooms. */
object GroupWatch {
    /** Set by the app: follows a room while [Player] shows the video; returns how to stop following. */
    @Volatile var attach: ((videoId: String, player: Player) -> () -> Unit)? = null

    /** A video the app wants opened on the YouTube page, read once. */
    val open = MutableStateFlow<String?>(null)

    /** True while the room is on this video: it decides what comes next and at what speed. */
    @Volatile var leadsQueue: (videoId: String) -> Boolean = { false }

    /** False in a room where someone else skips sponsors for everyone, or nobody does. */
    @Volatile var mayAutoSkip: (videoId: String) -> Boolean = { true }

    /**
     * Set by the app: puts a video or song in the room, opening one if needed. [now] plays it straight away;
     * [atMs] is where a new room starts, for a video already being watched.
     */
    var share: ((videoId: String, title: String, thumbnail: String?, now: Boolean, atMs: Long?) -> Unit)? = null

    val inRoom = MutableStateFlow(false)

    /** The video or song the room is on. */
    val roomVideo = MutableStateFlow<String?>(null)
}

/** What the "watch in group" button says for [videoId]; null while the room is already on it. */
@Composable
internal fun groupLabel(videoId: String): String? {
    val inRoom = GroupWatch.inRoom.collectAsState().value
    val roomVideo = GroupWatch.roomVideo.collectAsState().value
    return when {
        !inRoom -> stringResource(R.string.room_watch_together)
        roomVideo == videoId -> null
        else -> stringResource(R.string.room_add)
    }
}
