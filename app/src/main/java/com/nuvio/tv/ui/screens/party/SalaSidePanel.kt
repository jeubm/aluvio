@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.nuvio.tv.ui.screens.party

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.composed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.core.party.PartyMedia
import kotlinx.coroutines.flow.MutableStateFlow

/** Whatever is watched in a room opens with the room beside it. */
internal object SalaOpen {
    /** A title the navigation has to open for the room. */
    val watch = MutableStateFlow<PartyMedia?>(null)
    /** The next player to start shows the room panel. */
    var panel by mutableStateOf(false)
}

internal val SALA_PANEL_WIDTH = 360.dp

/** Moving towards the video closes the panel, as long as there is nothing else to focus that way. */
internal fun Modifier.salaBackToVideo(onClose: () -> Unit): Modifier = composed {
    val focus = LocalFocusManager.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val direction = if (rtl) FocusDirection.Right else FocusDirection.Left
    val key = if (rtl) Key.DirectionRight else Key.DirectionLeft
    focusProperties { onExit = { if (requestedFocusDirection == direction) cancelFocusChange() } }
        .focusGroup()
        .onKeyEvent { event ->
            if (event.key != key) return@onKeyEvent false
            if (event.type == KeyEventType.KeyDown && !focus.moveFocus(direction)) onClose()
            true
        }
}

/** The room beside a player that has no party panel of its own (YouTube and lives). */
@Composable
internal fun SalaSidePanel(playerMedia: PartyMedia?, onClose: () -> Unit) {
    val repository = LocalSalaParty.current ?: return
    val state = repository.state.collectAsStateWithLifecycle().value
    val profile = repository.profile.collectAsStateWithLifecycle().value
    val party = state.party ?: return
    androidx.activity.compose.BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        PartyPanel(
            state = state,
            profile = profile,
            playerMedia = playerMedia ?: party.media,
            isSupported = true,
            canStart = true,
            canShareStream = false,
            onStart = {},
            onSwitchParty = {},
            onWatchWithParty = {},
            onLeave = { onClose(); repository.leave() },
            onEnd = { onClose(); repository.end() },
            onRemove = { repository.removeMember(it.id) },
            onHostOnlyChange = repository::setHostOnly,
            onSharingChange = repository::setSharing,
            behindMs = null,
            onCatchUp = {},
            onClose = onClose,
            friends = { SalaFriendsSection(repository, party) },
        )
    }
}
