package com.nuvio.tv.ui.screens.party

import androidx.compose.runtime.remember
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.theme.aluvioPanel
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.party.SalaSession
import com.nuvio.tv.core.party.TvVoice
import com.nuvio.tv.ui.screens.settings.SettingsActionRow
import com.nuvio.tv.ui.theme.NuvioTheme

/** The TV listens to the call; the QR turns the phone into its microphone. */
@Composable
internal fun SalaVoicePanel(onClose: () -> Unit) {
    val context = LocalContext.current
    val state by SalaSession.state.collectAsStateWithLifecycle()
    val room = state.room ?: return
    LaunchedEffect(Unit) { TvVoice.join(context) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusAfterFrames() }
    val talking = room.members.filter { it.voice && it.id != state.memberId }.joinToString { it.name + if (it.muted) " 🔇" else "" }

    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.width(380.dp).clip(RoundedCornerShape(16.dp)).aluvioPanel(NuvioTheme.colors.BackgroundCard).padding(20.dp)
                .focusRequester(first).focusGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.sala_tv_voice), style = MaterialTheme.typography.titleLarge, color = NuvioTheme.colors.TextPrimary)
            InviteQr("${SalaSession.inviteLink(room.inviteCode)}?mic=${state.memberId}_${TvVoice.pairKey}", size = 180.dp)
            Text(stringResource(R.string.sala_tv_voice_hint), textAlign = TextAlign.Center, color = NuvioTheme.colors.TextSecondary)
            if (talking.isNotEmpty()) Text(talking, textAlign = TextAlign.Center, color = NuvioTheme.colors.TextPrimary)
            SettingsActionRow(
                title = stringResource(R.string.sala_tv_voice_leave), subtitle = null,
                onClick = { TvVoice.leave(); onClose() },
            )
        }
    }
}
