package com.nuvio.tv.core.party

import android.content.Context
import android.media.AudioAttributes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.json.JSONObject
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * The call on the TV: it only listens. A phone joins the same room as the microphone and tells the TV which
 * member it is, so the TV never plays its owner's own voice. Every call comes from the main thread.
 */
internal object TvVoice {
    private class Peer(val connection: PeerConnection) {
        var described = false
        val early = mutableListOf<IceCandidate>()
        var track: AudioTrack? = null
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val peers = mutableMapOf<String, Peer>()
    /** Goes in the QR, so only a phone that saw this screen can take the remote. */
    val pairKey: String = java.util.UUID.randomUUID().toString().take(12)
    /** The phones that are this TV's microphone. */
    private val microphones = mutableSetOf<String>()
    private var factory: PeerConnectionFactory? = null
    private var servers: List<PeerConnection.IceServer> = emptyList()
    private var watching: Job? = null
    private val _listening = MutableStateFlow(false)
    val listening = _listening.asStateFlow()

    fun join(context: Context) {
        if (factory != null || watching != null) return
        val app = context.applicationContext
        watching = scope.launch {
            val call = SalaSession.voiceJoin()
            if (call == null) {
                watching = null
                return@launch
            }
            // The TV has nothing to say.
            SalaSession.voiceMute(true)
            start(app, call.second)
            call.first.forEach(::offer)
            _listening.value = true
            var seen = false
            SalaSession.state.collect { state ->
                val room = state.room
                val me = room?.members?.firstOrNull { it.id == state.memberId }
                if (me?.voice == true) seen = true
                if (me == null || (seen && state.connected && !me.voice)) {
                    stop()
                } else {
                    val present = room.members.filter { it.voice && it.id != me.id }.map { it.id }.toSet()
                    (peers.keys - present).forEach { peers.remove(it)?.connection?.dispose() }
                }
            }
        }
    }

    fun leave() {
        if (factory == null) return
        scope.launch { SalaSession.voiceLeave() }
        stop()
    }

    private fun stop() {
        watching?.cancel()
        watching = null
        peers.values.forEach { it.connection.dispose() }
        peers.clear()
        microphones.clear()
        factory?.dispose()
        factory = null
        _listening.value = false
    }

    private fun start(context: Context, iceServers: List<JsonObject>) {
        servers = iceServers.flatMap { server ->
            val urls = when (val value = server["urls"] ?: server["url"]) {
                is JsonArray -> value.filterIsInstance<JsonPrimitive>().map { it.content }
                is JsonPrimitive -> listOf(value.content)
                else -> emptyList()
            }
            urls.map {
                PeerConnection.IceServer.builder(it)
                    .setUsername((server["username"] as? JsonPrimitive)?.content.orEmpty())
                    .setPassword((server["credential"] as? JsonPrimitive)?.content.orEmpty())
                    .createIceServer()
            }
        }
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
        // Voices come out with the film, not as a phone call.
        val device = JavaAudioDeviceModule.builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            .createAudioDeviceModule()
        factory = PeerConnectionFactory.builder().setAudioDeviceModule(device).createPeerConnectionFactory()
        device.release()
    }

    fun onSignal(from: String, data: String) {
        scope.launch {
            val message = runCatching { JSONObject(data) }.getOrNull() ?: return@launch
            val type = message.optString("type")
            if (type == "companion") {
                microphones.add(from)
                peers[from]?.track?.setVolume(0.0)
                // As cohost the phone runs the room; only our host can name one.
                val sala = SalaSession.state.value
                if (message.optString("key") == pairKey && sala.memberId == sala.room?.hostId) SalaSession.setCohost(from)
                return@launch
            }
            val link = peers[from] ?: connect(from) ?: return@launch
            when (type) {
                "offer", "answer" -> {
                    val remote = SessionDescription(SessionDescription.Type.fromCanonicalForm(type), message.optString("sdp"))
                    link.described = false
                    link.connection.setRemoteDescription(
                        observer(from, link, onSet = {
                            link.described = true
                            link.early.forEach(link.connection::addIceCandidate)
                            link.early.clear()
                            if (type == "offer") {
                                link.connection.createAnswer(observer(from, link) { describe(from, link, it) }, MediaConstraints())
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
    }

    private fun offer(peer: String) {
        val link = connect(peer) ?: return
        link.connection.addTransceiver(
            MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
            RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY),
        )
        link.connection.createOffer(observer(peer, link) { describe(peer, link, it) }, MediaConstraints())
    }

    private fun describe(peer: String, link: Peer, description: SessionDescription) {
        link.connection.setLocalDescription(
            observer(peer, link, onSet = {
                send(peer, JSONObject().put("type", description.type.canonicalForm()).put("sdp", description.description))
            }),
            description,
        )
    }

    private fun send(peer: String, message: JSONObject) {
        scope.launch { SalaSession.voiceSignal(peer, message.toString()) }
    }

    private fun connect(peer: String): Peer? {
        val factory = factory ?: return null
        var link: Peer? = null
        val configuration = PeerConnection.RTCConfiguration(servers).apply { sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN }
        val connection = factory.createPeerConnection(
            configuration,
            object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) = onMain(peer, link) {
                    send(
                        peer,
                        JSONObject().put("type", "candidate").put("mid", candidate.sdpMid)
                            .put("index", candidate.sdpMLineIndex).put("sdp", candidate.sdp),
                    )
                }

                override fun onAddTrack(receiver: RtpReceiver, streams: Array<out MediaStream>) = onMain(peer, link) {
                    val track = receiver.track() as? AudioTrack ?: return@onMain
                    link?.track = track
                    if (peer in microphones) track.setVolume(0.0)
                }

                override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) = Unit
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
                override fun onAddStream(stream: MediaStream) = Unit
                override fun onRemoveStream(stream: MediaStream) = Unit
                override fun onDataChannel(channel: DataChannel) = Unit
                override fun onRenegotiationNeeded() = Unit
            },
        ) ?: return null
        return Peer(connection).also {
            link = it
            peers[peer] = it
        }
    }

    /** WebRTC calls back on its own thread, possibly after the link was closed. */
    private fun onMain(peer: String, link: Peer?, block: () -> Unit) {
        scope.launch { if (link != null && peers[peer] === link) block() }
    }

    private fun observer(peer: String, link: Peer, onSet: () -> Unit = {}, onCreated: (SessionDescription) -> Unit = {}): SdpObserver =
        object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription) = onMain(peer, link) { onCreated(description) }
            override fun onSetSuccess() = onMain(peer, link, onSet)
            override fun onCreateFailure(error: String?) = Unit
            override fun onSetFailure(error: String?) = Unit
        }
}
