package com.nuvio.app.features.party.salas

import nuvio.composeapp.generated.resources.sala_invite_short
import nuvio.composeapp.generated.resources.sala_created
import nuvio.composeapp.generated.resources.Res
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.DisposableEffect
import com.nuvio.app.core.ui.PlatformBackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.ResizeForKeyboard
import com.nuvio.app.features.player.rememberIsInPictureInPicture

/** True while the room sits under the player; the room bar then replaces the player's top buttons. */
internal val LocalSalaBelow = compositionLocalOf { false }

/** Held upright inside a room, the player shrinks to the top and the room sits under it. */
@Composable
internal fun SalaPlayerFrame(modifier: Modifier, onBack: () -> Unit, player: @Composable (Modifier, () -> Unit) -> Unit) {
    val state by SalaSession.state.collectAsStateWithLifecycle()
    val room = state.room
    val window = LocalWindowInfo.current.containerSize
    val inPip = rememberIsInPictureInPicture()
    val roomBelow = room != null && window.height > window.width && !inPip
    DisposableEffect(Unit) {
        onDispose {
            SalaUi.landscape = null
            SalaUi.justCreated = false
        }
    }
    val back: () -> Unit = {
        when {
            room == null -> onBack()
            !roomBelow -> SalaUi.landscape = false
            else -> {
                onBack()
                SalaActions.closedPlayer()
            }
        }
    }
    // The player keeps its place in the tree, so turning the phone does not restart it.
    Column(modifier.fillMaxSize().background(Color.Black).then(if (roomBelow) Modifier.statusBarsPadding() else Modifier)) {
        Box(if (roomBelow) Modifier.fillMaxWidth().aspectRatio(16f / 9f) else Modifier.fillMaxWidth().weight(1f)) {
            // Before the player, so its own panels still close first. In a room, back goes from the
            // wide video to the small one with the chat, and only from there out of the video.
            PlatformBackHandler(enabled = room != null && !inPip, onBack = back)
            CompositionLocalProvider(LocalSalaBelow provides roomBelow) { player(Modifier, back) }
            if (roomBelow && room != null) SalaTopBar(state, room, back)
            if (SalaUi.justCreated && room != null) {
                LaunchedEffect(Unit) {
                    delay(8_000)
                    SalaUi.justCreated = false
                }
                val share = rememberSalaShare(room.inviteCode)
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(Res.string.sala_created))
                        TextButton(onClick = share) { Text(stringResource(Res.string.sala_invite_short)) }
                    }
                }
            }
            // Held sideways the room is not on screen, so a guest's request shows over the video.
            if (!roomBelow && !inPip && state.playbackRequests.isNotEmpty()) {
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp).widthIn(max = 420.dp),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column { SalaRequestRows(state) }
                }
            }
        }
        if (roomBelow && room != null) {
            ResizeForKeyboard()
            SalaRoomPanel(state, room, Modifier.weight(1f).imePadding().navigationBarsPadding(), embedded = true)
        }
    }
}
