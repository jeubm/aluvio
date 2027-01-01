package com.nuvio.app.features.party.salas

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
    private var silent = false
    private var source: AudioSource? = null
    private var microphone: AudioTrack? = null
    private var servers: List<PeerConnection.IceServer> = emptyList()
    private var send: (String, String) -> Unit = { _, _ -> }
    private var previousMode = AudioManager.MODE_NORMAL
    private var previousSpeaker = false
    private var credentials: List<SalaIceServer> = emptyList()
    private val audio get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Suppress("DEPRECATION")
    private var speakingListener: (Set<String>) -> Unit = {}
    private val loud = mutableSetOf<String>()

    /** Publishes what the last round heard and asks each link for its audio levels again. */
    private val listen = object : Runnable {
        override fun run() {
            speakingListener(loud.toSet())
            loud.clear()
            peers.forEach { (id, link) ->
                link.connection.getStats { report ->
                    report.statsMap.values.forEach { stats ->
                        val who = when (stats.type) {
                            "inbound-rtp" -> id
                            "media-source" -> ""
                            else -> return@forEach
                        }
                        val level = stats.members["audioLevel"] as? Double ?: return@forEach
                        if (level > SPEAKING_LEVEL) main.post { loud.add(who) }
                    }
                }
            }
            main.postDelayed(this, SPEAKING_EVERY_MS)
        }
    }

    override fun onSpeaking(listener: (Set<String>) -> Unit) {
        speakingListener = listener
    }

    override fun start(iceServers: List<SalaIceServer>, send: (to: String, data: String) -> Unit) {
        stop()
        // After stop(), which cancels it.
        main.postDelayed(listen, SPEAKING_EVERY_MS)
        this.send = send
        servers = iceServers.toRtc()
        credentials = iceServers
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions(),
        )
        val device = JavaAudioDeviceModule.builder(context).createAudioDeviceModule()
        // WebRTC ties itself to the Wi-Fi under a VPN, which Android forbids, so nothing would get out.
        val options = PeerConnectionFactory.Options().apply { disableNetworkMonitor = context.onVpn() }
        factory = PeerConnectionFactory.builder().setOptions(options).setAudioDeviceModule(device).createPeerConnectionFactory().also {
            source = it.createAudioSource(MediaConstraints())
            microphone = it.createAudioTrack("voice", source)
        }
        device.release()
        // Echo cancellation needs the communication mode; the speaker keeps the film audible.
        previousMode = audio.mode
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        previousSpeaker = audio.isSpeakerphoneOn
        audio.isSpeakerphoneOn = true
        SalaVoiceService.start(context)
    }

    override fun update(iceServers: List<SalaIceServer>) {
        if (factory == null || iceServers.isEmpty() || iceServers == credentials) return
        credentials = iceServers
        servers = iceServers.toRtc()
        // A relay already in use keeps its old credential until the link is restarted.
        peers.forEach { (id, link) ->
            link.connection.setConfiguration(configuration())
            if (link.offerer) call(id, link, restart = true)
        }
    }

    private fun Context.onVpn(): Boolean {
        val networks = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return networks.getNetworkCapabilities(networks.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }

    private fun List<SalaIceServer>.toRtc() = map { server ->
        PeerConnection.IceServer.builder(server.url)
            .setUsername(server.username.orEmpty())
            .setPassword(server.credential.orEmpty())
            .createIceServer()
    }

    private fun configuration() = PeerConnection.RTCConfiguration(servers).apply {
        sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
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
        var link: Peer? = null
        val connection = factory.createPeerConnection(
            configuration(),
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
                    track.setVolume(if (silent) 0.0 else (volumes[peer] ?: 1f) * MAX_GAIN)
                }

                override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
                // The network changed or the relay dropped: the caller renegotiates, a few times at most.
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) = onMain(peer, link) {
                    val current = link ?: return@onMain
                    // The limit is per outage, not per call: a long call survives many network changes.
                    if (state == PeerConnection.IceConnectionState.CONNECTED) current.restarts = 0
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
        if (!silent) peers[peer]?.track?.setVolume(volume * MAX_GAIN)
    }

    override fun setSilent(silent: Boolean) {
        this.silent = silent
        peers.forEach { (id, link) -> link.track?.setVolume(if (silent) 0.0 else (volumes[id] ?: 1f) * MAX_GAIN) }
    }

    @Suppress("DEPRECATION")
    override fun stop() {
        main.removeCallbacks(listen)
        loud.clear()
        if (factory == null) return
        retain(emptySet())
        volumes.clear()
        silent = false
        microphone?.dispose()
        source?.dispose()
        factory?.dispose()
        microphone = null
        source = null
        factory = null
        audio.isSpeakerphoneOn = previousSpeaker
        audio.mode = previousMode
        SalaVoiceService.stop(context)
    }

    private companion object {
        // shortcut: one fixed threshold; tune it if quiet voices do not light up on real phones.
        const val SPEAKING_LEVEL = 0.02
        const val SPEAKING_EVERY_MS = 300L
        /** WebRTC volume goes 0..10; the slider's top is a small boost over normal. */
        const val MAX_GAIN = 1.5
    }
}
