package com.nuvio.app.features.party.salas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

/**
 * After scanning the TV's QR: once in that room the phone becomes its remote, and asks for the
 * microphone to join as the TV's. Without the microphone, what it asks for needs an OK on the TV.
 */
@Composable
internal fun SalaCompanionHost() {
    val state by SalaSession.state.collectAsState()
    SalaVoice.remoteOf?.let { tv -> SalaRemote(state, tv) }
    val tv = SalaVoice.companionOf?.substringBefore('_') ?: return
    val ask = SalaVoice.microphone?.invoke { granted ->
        if (granted) SalaVoice.join {} else SalaVoice.companionOf = null
    } ?: return
    val there = state.room?.members?.any { it.id == tv } == true
    LaunchedEffect(tv, there) {
        if (!there) return@LaunchedEffect
        SalaVoice.remoteOf = tv
        if (SalaVoice.state.value.joined) SalaVoice.becomeCompanion() else ask()
    }
}
