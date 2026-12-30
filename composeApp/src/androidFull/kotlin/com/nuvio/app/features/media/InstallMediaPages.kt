package com.nuvio.app.features.media

import com.nuvio.mobilemedia.LocalMiniBarBackground
import com.nuvio.app.core.ui.glass.GlassBarSurface
import androidx.compose.runtime.CompositionLocalProvider
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.nuvio
import com.nuvio.mobilemedia.ContinueVideos
import com.nuvio.mobilemedia.MobileMedia
import com.nuvio.mobilemedia.MusicBar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_nav_music
import org.jetbrains.compose.resources.stringResource

internal fun installMediaPages(app: Context) {
    installGroupYouTube()
    MediaPages.content = { video, profile ->
        key(video, profile) {
            val tokens = MaterialTheme.nuvio
            Surface(
                color = Color.Transparent,
                contentColor = tokens.colors.textPrimary,
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(horizontal = 16.dp)) {
                    CompositionLocalProvider(LocalMiniBarBackground provides { GlassBarSurface(null, it) }) { MobileMedia.Panel(
                        profile = profile,
                        video = video,
                        whileBrowsing = true,
                        title = if (video) "YouTube" else stringResource(Res.string.compose_nav_music),
                        onBack = null,
                    ) }
                }
            }
        }
    }
    MediaPages.musicBar = { profile, modifier, openMusic ->
        LaunchedEffect(profile) { MobileMedia.checkProfile(app, profile, enabled = true) }
        val haze = LocalNavBarHazeState.current
        MusicBar(modifier, background = { GlassBarSurface(haze, it) }, openMusic = openMusic)
    }
    MediaPages.homeVideos = { profile ->
        ContinueVideos(profile) { videoId, done ->
            LaunchedEffect(videoId) {
                MediaPages.playFromHome?.invoke(videoId)
                done()
            }
        }
    }
    MediaPages.forget = { profile -> CoroutineScope(Dispatchers.IO).launch { MobileMedia.forget(app, profile) } }
}
