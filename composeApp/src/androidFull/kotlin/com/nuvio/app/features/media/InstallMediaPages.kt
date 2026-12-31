package com.nuvio.app.features.media

import com.nuvio.mobilemedia.LocalPanelBackground
import com.nuvio.app.core.ui.nuvioPanelBackground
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
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.storage.PlatformLocalAccountDataCleaner
import com.nuvio.app.features.settings.LocalBackup
import com.nuvio.mobilemedia.music.openMusicSecureStore
import nuvio.composeapp.generated.resources.video_download_started
import nuvio.composeapp.generated.resources.video_saved_done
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
    LocalBackup.encryptedStore = ::openMusicSecureStore
    PlatformLocalAccountDataCleaner.forgetMedia = { context ->
        CoroutineScope(Dispatchers.Main).launch { MobileMedia.forgetAccount(context) }
    }
    MediaPages.content = { video, profile ->
        key(video, profile) {
            val tokens = MaterialTheme.nuvio
            val started = stringResource(Res.string.video_download_started)
            val saved = stringResource(Res.string.video_saved_done)
            Surface(
                color = Color.Transparent,
                contentColor = tokens.colors.textPrimary,
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(horizontal = 16.dp)) {
                    CompositionLocalProvider(
                        LocalMiniBarBackground provides { GlassBarSurface(null, it) },
                        LocalPanelBackground provides Modifier.nuvioPanelBackground(tokens.colors.surfaceDialog),
                    ) { MobileMedia.Panel(
                        profile = profile,
                        video = video,
                        whileBrowsing = true,
                        title = if (video) "YouTube" else stringResource(Res.string.compose_nav_music),
                        onBack = null,
                        download = if (video) ({ id, name, _ ->
                            VideoSaveWorker.start(app, profile, id, name)
                            NuvioToastController.show(started)
                        }) else null,
                        save = if (video) ({ list, id, name, channel ->
                            SavedVideos.add(app, profile, list, id, name, channel)
                            NuvioToastController.show(saved)
                        }) else null,
                        // No private music servers: the phone's own page is only for saved videos.
                        personal = if (video) ({ SavedVideos.Page(app, profile) }) else null,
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
    MediaPages.forget = { profile -> CoroutineScope(Dispatchers.IO).launch { MobileMedia.forget(app, profile) }; SavedVideos.forget(app, profile) }
}
