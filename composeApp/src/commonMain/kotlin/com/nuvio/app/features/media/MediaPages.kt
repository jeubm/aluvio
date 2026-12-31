package com.nuvio.app.features.media

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import dev.chrisbanes.haze.HazeState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** YouTube and Music pages, installed at startup by the Android full build. Null elsewhere, which hides their tabs. */
/** The menu bar's blur source, for the music bar floating next to it. */
internal val LocalNavBarHazeState = staticCompositionLocalOf<HazeState?> { null }

internal object MediaPages {
    var content: (@Composable (video: Boolean, profile: Int) -> Unit)? = null

    /** Read by floating buttons, so they don't cover the bar. */
    var musicBarShown by mutableStateOf(false)

    /** Music controls shown above the menu bar. Returns true while they are on screen. */
    var musicBar: (@Composable (profile: Int, modifier: Modifier, openMusic: () -> Unit) -> Boolean)? = null

    /** Deletes a profile's linked accounts and media data. */
    var forget: ((profile: Int) -> Unit)? = null

    /** Opens a video on the YouTube page, for the rooms. */
    var openVideo: ((videoId: String) -> Unit)? = null

    /** Home's "continue watching" row of YouTube videos; draws nothing when there are none. */
    var homeVideos: (@Composable (profile: Int) -> Unit)? = null

    /** Set by the app shell: shows the YouTube page on this video. */
    var playFromHome: ((videoId: String) -> Unit)? = null
}
