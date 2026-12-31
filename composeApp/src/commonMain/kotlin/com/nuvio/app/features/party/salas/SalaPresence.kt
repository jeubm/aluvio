package com.nuvio.app.features.party.salas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.nuvio.app.core.deeplink.handleAppUrl
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.features.party.PartyRepository
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.sala_cancel
import nuvio.composeapp.generated.resources.sala_control_no
import nuvio.composeapp.generated.resources.sala_link_asked
import nuvio.composeapp.generated.resources.sala_link_share
import nuvio.composeapp.generated.resources.sala_link_warning
import nuvio.composeapp.generated.resources.sala_invite_message
import nuvio.composeapp.generated.resources.sala_invite_title
import nuvio.composeapp.generated.resources.sala_join
import org.jetbrains.compose.resources.stringResource

/** While the app is on screen: tells friends we are connected and shows their invitations. */
@Composable
internal fun SalaPresence() {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                SalaFriends.refresh()
                delay(60_000)
            }
        }
    }
    val social by SalaFriends.state.collectAsStateWithLifecycle()
    val invite = social.invite
    NuvioStatusModal(
        title = stringResource(Res.string.sala_invite_title),
        message = stringResource(Res.string.sala_invite_message, invite?.from.orEmpty()),
        isVisible = invite != null,
        confirmText = stringResource(Res.string.sala_join),
        dismissText = stringResource(Res.string.sala_cancel),
        onConfirm = {
            SalaFriends.dismissInvite()
            invite?.let { handleAppUrl("aluvio://join/${it.code}") }
        },
        onDismiss = { SalaFriends.dismissInvite() },
    )
    val room by SalaSession.state.collectAsStateWithLifecycle()
    NuvioStatusModal(
        title = stringResource(Res.string.sala_link_asked, room.linkAsk.orEmpty()),
        message = stringResource(Res.string.sala_link_warning),
        isVisible = room.linkAsk != null,
        confirmText = stringResource(Res.string.sala_link_share),
        dismissText = stringResource(Res.string.sala_control_no),
        onConfirm = {
            SalaSession.clearLinkAsk()
            PartyRepository.shareCurrentOnce()
        },
        onDismiss = { SalaSession.clearLinkAsk() },
    )
}
