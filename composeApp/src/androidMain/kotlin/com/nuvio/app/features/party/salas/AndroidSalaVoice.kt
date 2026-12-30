package com.nuvio.app.features.party.salas

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

internal fun installSalaVoice(context: Context) {
    SalaVoice.engine = AndroidSalaVoice(context.applicationContext)
    SalaVoice.microphone = { onResult ->
        val current = LocalContext.current
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
        val ask: () -> Unit = {
            if (ContextCompat.checkSelfPermission(current, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                onResult(true)
            } else {
                launcher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        ask
    }
}

/** A mesh of audio-only peer connections. Every public call comes from the main thread. */
private class AndroidSalaVoice(private val context: Context) : SalaVoiceEngine {
    private class Peer(val connection: PeerConnection) {
        var described = false
        val early = mutableListOf<IceCandidate>()
        var track: AudioTrack? = null
        /** Set on the side that called, which is the side that retries. */
        var offerer = false
        var restarts = 0
    }

    private val peers = mutableMapOf<String, Peer>()
    private val main = android.os.Handler(context.mainLooper)
    /** Kept apart from the links, so someone who reconnects stays as loud as before. */
    private val volumes = mutableMapOf<String, Float>()
    private var factory: PeerConnectionFactory? = null
    private var source: AudioSource? = null
    private var microphone: AudioTrack? = null
    private var servers: List<PeerConnection.IceServer> = emptyList()
    private var send: (String, String) -> Unit = { _, _ -> }
    private var previousMode = AudioManager.MODE_NORMAL
    private val audio get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Suppress("DEPRECATION")
    override fun start(iceServers: List<SalaIceServer>, send: (to: String, data: String) -> Unit) {
        stop()
        this.send = send
        servers = iceServers.map { server ->
            PeerConnection.IceServer.builder(server.url)
                .setUsername(server.username.orEmpty())
                .setPassword(server.credential.orEmpty())
                .createIceServer()
        }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions(),
        )
        val device = JavaAudioDeviceModule.builder(context).createAudioDeviceModule()
        factory = PeerConnectionFactory.builder().setAudioDeviceModule(device).createPeerConnectionFactory().also {
            source = it.createAudioSource(MediaConstraints())
            microphone = it.createAudioTrack("voice", source)
        }
        device.release()
        // Echo cancellation needs the communication mode; the speaker keeps the film audible.
        previousMode = audio.mode
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        audio.isSpeakerphoneOn = true
    }

    override fun offer(peer: String) {
        val link = connect(peer) ?: return
        link.offerer = true
        call(peer, link, restart = false)
    }

    private fun call(peer: String, link: Peer, restart: Boolean) {
        val constraints = MediaConstraints()
        if (restart) constraints.mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
        link.connection.createOffer(sdp(peer, link) { describe(peer, link, it) }, constraints)
    }

    override fun signal(from: String, data: String) {
        val message = runCatching { JSONObject(data) }.getOrNull() ?: return
        val link = peers[from] ?: connect(from) ?: return
        when (val type = message.optString("type")) {
            "offer", "answer" -> {
                val remote = SessionDescription(SessionDescription.Type.fromCanonicalForm(type), message.optString("sdp"))
                // Candidates of the new description wait for it, also on a restart.
                link.described = false
                link.connection.setRemoteDescription(
                    sdp(from, link, onSet = {
                        link.described = true
                        link.early.forEach(link.connection::addIceCandidate)
                        link.early.clear()
                        if (type == "offer") {
                            link.connection.createAnswer(sdp(from, link) { describe(from, link, it) }, MediaConstraints())
                        }
                    }),
                    remote,
                )
            }
            "candidate" -> {
                val candidate = IceCandidate(message.optString("mid"), message.optInt("index"), message.optString("sdp"))
                if (link.described) link.connection.addIceCandidate(candidate) else link.early.add(candidate)
            }
        }
    }

    private fun describe(peer: String, link: Peer, description: SessionDescription) {
        link.connection.setLocalDescription(
            sdp(peer, link, onSet = {
                send(peer, JSONObject().put("type", description.type.canonicalForm()).put("sdp", description.description).toString())
            }),
            description,
        )
    }

    private fun connect(peer: String): Peer? {
        val factory = factory ?: return null
        val configuration = PeerConnection.RTCConfiguration(servers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        var link: Peer? = null
        val connection = factory.createPeerConnection(
            configuration,
            object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) = onMain(peer, link) {
                    send(
                        peer,
                        JSONObject().put("type", "candidate").put("mid", candidate.sdpMid)
                            .put("index", candidate.sdpMLineIndex).put("sdp", candidate.sdp).toString(),
                    )
                }

                override fun onAddTrack(receiver: RtpReceiver, streams: Array<out MediaStream>) = onMain(peer, link) {
                    val track = receiver.track() as? AudioTrack ?: return@onMain
                    val current = link ?: return@onMain
                    current.track = track
                    track.setVolume((volumes[peer] ?: 1f) * MAX_GAIN)
                }

                override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
                // The network changed or the relay dropped: the caller renegotiates, a few times at most.
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) = onMain(peer, link) {
                    val current = link ?: return@onMain
                    if (state == PeerConnection.IceConnectionState.FAILED && current.offerer && current.restarts < 3) {
                        current.restarts++
                        current.described = false
                        call(peer, current, restart = true)
                    }
                }
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
                override fun onAddStream(stream: MediaStream) = Unit
                override fun onRemoveStream(stream: MediaStream) = Unit
                override fun onDataChannel(channel: DataChannel) = Unit
                override fun onRenegotiationNeeded() = Unit
            },
        ) ?: return null
        connection.addTrack(microphone ?: return null, listOf("voice"))
        return Peer(connection).also {
            link = it
            peers[peer] = it
        }
    }

    /** WebRTC calls back on its own thread, possibly after the link was closed. */
    private fun onMain(peer: String, link: Peer?, block: () -> Unit) {
        main.post { if (link != null && peers[peer] === link) block() }
    }

    /** Answers may arrive after the link was closed or replaced: then they are ignored. */
    private fun sdp(peer: String, link: Peer, onSet: () -> Unit = {}, onCreated: (SessionDescription) -> Unit = {}): SdpObserver =
        object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription) = onMain(peer, link) { onCreated(description) }
            override fun onSetSuccess() = onMain(peer, link, onSet)
            override fun onCreateFailure(error: String?) = Unit
            override fun onSetFailure(error: String?) = Unit
        }

    override fun retain(present: Set<String>) {
        (peers.keys - present).forEach { peers.remove(it)?.connection?.dispose() }
    }

    override fun setMuted(muted: Boolean) {
        microphone?.setEnabled(!muted)
    }

    override fun setVolume(peer: String, volume: Float) {
        volumes[peer] = volume
        peers[peer]?.track?.setVolume(volume * MAX_GAIN)
    }

    @Suppress("DEPRECATION")
    override fun stop() {
        if (factory == null) return
        retain(emptySet())
        volumes.clear()
        microphone?.dispose()
        source?.dispose()
        factory?.dispose()
        microphone = null
        source = null
        factory = null
        audio.isSpeakerphoneOn = false
        audio.mode = previousMode
    }

    private companion object {
        /** WebRTC volume goes 0..10; the slider's top is a small boost over normal. */
        const val MAX_GAIN = 1.5
    }
}
