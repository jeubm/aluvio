package com.nuvio.app.features.party.salas

import kotlinx.serialization.json.put
import kotlinx.serialization.json.buildJsonObject
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SalaIceServer(val url: String, val username: String?, val credential: String?)

/** The platform's WebRTC: one audio link to each other person in the call. */
interface SalaVoiceEngine {
    fun start(iceServers: List<SalaIceServer>, send: (to: String, data: String) -> Unit)

    /** New relay credentials for the links of a running call. */
    fun update(iceServers: List<SalaIceServer>)

    /** We just arrived, so we make the first move with [peer]. */
    fun offer(peer: String)
    fun signal(from: String, data: String)

    /** Keeps only the links to [present]. */
    fun retain(present: Set<String>)
    fun setMuted(muted: Boolean)
    fun setVolume(peer: String, volume: Float)
    /** Plays nobody: this phone is only the microphone of a TV. */
    fun setSilent(silent: Boolean) {}
    fun stop()

    /** Reports who is talking while the call runs: member ids, and "" for this phone. */
    fun onSpeaking(listener: (Set<String>) -> Unit) {}
}

data class SalaVoiceState(
    val joined: Boolean = false,
    val joining: Boolean = false,
    val muted: Boolean = false,
    /** Only speaking while the button is held. */
    val pushToTalk: Boolean = false,
    val volumes: Map<String, Float> = emptyMap(),
    /** Who is talking right now: member ids, and "" for this phone. */
    val speaking: Set<String> = emptySet(),
)

/** Voice chat of the room. The server only relays the set-up messages; audio goes phone to phone (or TURN). */
object SalaVoice {
    var engine: SalaVoiceEngine? = null

    /** Returns a function that asks for the microphone and reports the answer. */
    var microphone: (@Composable (onResult: (Boolean) -> Unit) -> () -> Unit)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** The TV's QR, "memberId_key", until this phone has paired with it. */
    var companionOf by mutableStateOf<String?>(null)

    /** The TV this phone is the remote of. shortcut: lost on app restart, scan the QR again. */
    var remoteOf by mutableStateOf<String?>(null)

    /** Push to talk and no sound: the TV plays the voices, and an open microphone would echo them back. */
    fun becomeCompanion() {
        val (tv, key) = companionOf?.let { it.substringBefore('_') to it.substringAfter('_', "") } ?: return
        engine?.setSilent(true)
        setPushToTalk(true)
        scope.launch { SalaSession.voiceSignal(tv, buildJsonObject { put("type", "companion"); put("key", key) }.toString()) }
        companionOf = null
    }
    private val _state = MutableStateFlow(SalaVoiceState())
    val state = _state.asStateFlow()

    /** The relay credential lasts 4 h and the server renews it with over 1 h left, so this never lets it expire. */
    private const val CREDENTIAL_REFRESH_MS = 30 * 60 * 1000L
    private var refresh: Job? = null

    /** The room has shown us in the call, so vanishing from it later means we were dropped. */
    private var confirmed = false

    init {
        scope.launch {
            SalaSession.state.collect { sala ->
                if (!_state.value.joined) return@collect
                val room = sala.room
                val me = room?.members?.firstOrNull { it.id == sala.memberId }
                // Gone from the room, or the connection was renewed and the server forgot the call.
                if (me?.voice == true) confirmed = true
                if (me == null || (confirmed && sala.connected && !me.voice)) {
                    drop()
                } else {
                    engine?.retain(room.members.filter { it.voice && it.id != me.id }.map { it.id }.toSet())
                }
            }
        }
    }

    /**
     * Call after the microphone was allowed. Runs on the call's own scope, so closing the screen
     * half way cannot leave the server thinking we are talking.
     */
    fun join(onFailed: () -> Unit) {
        val engine = engine ?: return
        if (_state.value.joined || _state.value.joining) return
        _state.update { it.copy(joining = true) }
        scope.launch {
            val roomId = SalaSession.state.value.room?.roomId
            val call = SalaSession.voiceJoin()
            // Left, removed or ended while we were waiting: no call to start.
            if (roomId == null || SalaSession.state.value.room?.roomId != roomId) {
                _state.value = SalaVoiceState()
                return@launch
            }
            if (call == null) {
                _state.value = SalaVoiceState()
                onFailed()
                return@launch
            }
            engine.onSpeaking { heard ->
                _state.update {
                    val speaking = if (it.muted) heard - "" else heard
                    if (it.joined && it.speaking != speaking) it.copy(speaking = speaking) else it
                }
            }
            engine.start(call.iceServers) { to, data -> scope.launch { SalaSession.voiceSignal(to, data) } }
            call.peers.forEach(engine::offer)
            confirmed = false
            _state.value = SalaVoiceState(joined = true)
            becomeCompanion()
            refresh = scope.launch { keepCredentialsFresh(engine) }
        }
    }

    fun leave() {
        if (!_state.value.joined) return
        drop()
        scope.launch { SalaSession.voiceLeave() }
    }

    private suspend fun keepCredentialsFresh(engine: SalaVoiceEngine) {
        while (true) {
            delay(CREDENTIAL_REFRESH_MS)
            // Joining again is how the server hands out credentials; it also unmutes us there.
            val call = SalaSession.voiceJoin() ?: continue
            engine.update(call.iceServers)
            if (_state.value.muted) SalaSession.voiceMute(true)
        }
    }

    private fun drop() {
        refresh?.cancel()
        engine?.stop()
        _state.value = SalaVoiceState()
    }

    fun onSignal(from: String, data: String) {
        scope.launch { if (_state.value.joined) engine?.signal(from, data) }
    }

    fun setMuted(muted: Boolean) {
        if (!_state.value.joined) return
        engine?.setMuted(muted)
        _state.update { it.copy(muted = muted) }
        scope.launch { SalaSession.voiceMute(muted) }
    }

    fun setPushToTalk(enabled: Boolean) {
        _state.update { it.copy(pushToTalk = enabled) }
        setMuted(enabled)
    }

    fun setVolume(peer: String, volume: Float) {
        engine?.setVolume(peer, volume)
        _state.update { it.copy(volumes = it.volumes + (peer to volume)) }
    }
}
