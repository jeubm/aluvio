package com.nuvio.mobilemedia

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
}
