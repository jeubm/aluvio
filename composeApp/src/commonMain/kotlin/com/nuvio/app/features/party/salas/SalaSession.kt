package com.nuvio.app.features.party.salas

import com.nuvio.app.features.party.PartyClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.nuvio.app.core.sync.SyncClientIdentity
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import com.nuvio.app.core.build.AppVersionConfig
import com.nuvio.app.core.ui.NuvioToastController
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.sala_update_app
import org.jetbrains.compose.resources.getString

/** Planned address: the server is not deployed yet. */
internal const val SALAS_URL = "https://salas.jbejarano.com"

data class SalaState(
    val room: SalaSnapshot? = null,
    val memberId: String? = null,
    val connected: Boolean = false,
    val chat: List<SalaChatMessage> = emptyList(),
    val typing: Map<String, String> = emptyMap(),
    /** The host's shared link, as sent. */
    val sharedStream: JsonObject? = null,
    /** Guests who asked the host to run the room: member id to name. */
    val controlAsks: Map<String, String> = emptyMap(),
    /** A guest who asked for the host's link, by name. */
    val linkAsk: String? = null,
    /** The messages from before we arrived have been read. */
    val historyLoaded: Boolean = false,
    /** Guests' pending play/pause/seek requests, for the host and co-hosts. */
    val playbackRequests: List<SalaPlaybackRequest> = emptyList(),
    /** The last answer to our own request. */
    val playbackAnswer: SalaPlaybackAnswer? = null,
) {
    val isHost: Boolean get() = memberId != null && memberId == room?.hostId
    val canControl: Boolean get() = isHost || room?.controlMode == "shared"
}

enum class SalaNotice { Ended, Removed }

/**
 * The one room this device is in. State only changes on the main thread.
 * The resume keys are saved, so reopening the app gets back in while the server still holds the place (2 minutes).
 */
object SalaSession {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val clock = PartyClock()
    private val _state = MutableStateFlow(SalaState())
    val state = _state.asStateFlow()
    private val _notices = MutableSharedFlow<SalaNotice>(extraBufferCapacity = 4)
    val notices = _notices.asSharedFlow()

    private val _draws = MutableSharedFlow<SalaDraw>(extraBufferCapacity = 1)
    /** The roulette's results, for everyone to watch. */
    internal val draws = _draws.asSharedFlow()

    private val _videoReactions = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Messages that are just an emoji, to float over the video. */
    val videoReactions = _videoReactions.asSharedFlow()

    private val _reactions = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Every emoji someone sends, alone or onto a message, for the room button. */
    val reactions = _reactions.asSharedFlow()

    private var socket: SalaSocket? = null
    private var resumeToken: String? = null
    private var resumeJob: Job? = null

    /** Proves room membership to the server's HTTP routes; null when out of a room. */
    val authorization: String?
        get() {
            val room = _state.value.room ?: return null
            return "Bearer ${room.roomId}.${_state.value.memberId ?: return null}.${resumeToken ?: return null}"
        }

    /** The platform sets these at start-up: room, member and token on three tab-separated fields, "" when out. */
    var readResume: () -> String = { "" }
    var writeResume: (String) -> Unit = {}

    /** Back into the room the app was closed in. An expired place is forgotten without a notice. */
    suspend fun restore() {
        if (socket != null) return
        val saved = readResume()
        val (roomId, memberId, token) = saved.split('\t').takeIf { it.size == 3 } ?: return
        try {
            enter("room:resume") {
                put("roomId", roomId)
                put("memberId", memberId)
                put("resumeToken", token)
            }
        } catch (error: SalaException) {
            // Entering forgets the old place; put it back unless the server itself refused it.
            if (socket == null && error.code in setOf("OFFLINE", "TIMEOUT", "RATE_LIMIT", "INTERNAL")) writeResume(saved)
        }
    }

    fun nowMs(): Long = clock.nowMs()

    private val commands = Mutex()

    fun inviteLink(code: String): String = "$SALAS_URL/join/$code"

    suspend fun create(name: String, avatar: String? = null) = enter("room:create") {
        put("name", name)
        put("clientId", SyncClientIdentity.currentClientId())
        if (avatar != null) put("avatar", avatar)
    }

    suspend fun join(code: String, name: String, avatar: String? = null) = enter("room:join") {
        put("inviteCode", code)
        put("name", name)
        put("clientId", SyncClientIdentity.currentClientId())
        if (avatar != null) put("avatar", avatar)
    }

    /** How many are in a room, without joining it. */
    suspend fun preview(code: String): JsonObject {
        val probe = SalaSocket(SALAS_URL, onEvent = { _, _ -> }, onConnected = {})
        try {
            probe.connect()
            var attempt = 0
            while (true) {
                try {
                    return probe.request("room:preview", buildJsonObject { put("inviteCode", code) })["preview"] as? JsonObject
                        ?: throw SalaException("INTERNAL", "Bad answer.")
                } catch (error: SalaException) {
                    if (error.code != "OFFLINE" || ++attempt > 50) throw error
                    delay(100)
                }
            }
        } finally {
            probe.close()
        }
    }

    /** Leaves; the host ends the room for everyone with [end]. */
    fun leave() = quit("room:leave")

    fun end() = quit("room:end")

    suspend fun setShared(shared: Boolean) = send("room:control") { put("mode", if (shared) "shared" else "host") }

    suspend fun kick(memberId: String) = send("room:kick") { put("memberId", memberId) }

    suspend fun enqueue(media: SalaMedia, title: String, durationMs: Long? = null, meta: SalaMeta? = null) = send("queue:add") {
        put("media", SalaJson.encodeToJsonElement(media))
        put("title", title)
        if (meta != null) put("meta", SalaJson.encodeToJsonElement(meta))
        if (durationMs != null) put("durationMs", durationMs)
    }

    suspend fun removeFromQueue(itemId: String) = send("queue:remove") { put("itemId", itemId) }

    suspend fun moveInQueue(itemId: String, toIndex: Int) = send("queue:move") {
        put("itemId", itemId)
        put("toIndex", toIndex)
    }

    suspend fun next() = send("queue:next") { put("expectedRevision", revision()) }

    suspend fun load(media: SalaMedia, meta: SalaMeta? = null, positionMs: Long = 0, playing: Boolean = false) =
        command("load") {
            put("media", SalaJson.encodeToJsonElement(media))
            if (meta != null) put("meta", SalaJson.encodeToJsonElement(meta))
            put("positionMs", positionMs.coerceAtLeast(0))
            put("playing", playing)
        }

    /** Position, state and speed in one step; [atMs] is the server time the position was read at. */
    suspend fun sync(positionMs: Long, playing: Boolean, rate: Float, waiting: Boolean, atMs: Long) = command("sync") {
        put("positionMs", positionMs.coerceAtLeast(0))
        put("playing", playing)
        put("rate", rate)
        put("waiting", waiting)
        // Without a synced clock the server's own time is the better anchor.
        if (clock.isSynced) put("atMs", atMs)
    }

    suspend fun play() = command("play")

    suspend fun pause() = command("pause")

    suspend fun seek(positionMs: Long) = command("seek") { put("positionMs", positionMs.coerceAtLeast(0)) }

    suspend fun setRate(rate: Float) = command("rate") { put("rate", rate) }

    suspend fun setDuration(durationMs: Long) = command("duration") { put("durationMs", durationMs) }

    suspend fun ended() = command("ended")

    suspend fun setStatus(status: String, behindMs: Long? = null, contentKey: String? = null) = send("member:status") {
        put("status", status)
        if (behindMs != null) put("behindMs", behindMs)
        if (contentKey != null) put("contentKey", contentKey.take(200))
    }

    /** Host only; `null` stops sharing. */
    suspend fun shareStream(stream: JsonObject?) = send("stream:share") { put("stream", stream ?: JsonNull) }

    /** [nonce] is kept across retries, so a message whose answer got lost is not posted twice. */
    suspend fun sendChat(text: String, replyToId: String? = null, nonce: String? = null) = send("chat:send") {
        put("text", text)
        if (nonce != null) put("nonce", nonce)
        if (replyToId != null) put("replyToId", replyToId)
    }

    /** Like [sendChat] but returns the stored message, or null if it did not go out. */
    suspend fun sendChatMessage(text: String, nonce: String): SalaChatMessage? =
        runRequest("chat:send", buildJsonObject { put("text", text); put("nonce", nonce) })
            ?.get("message")?.let { decode<SalaChatMessage>(it) }

    suspend fun react(messageId: String, emoji: String) = send("chat:react") {
        put("messageId", messageId)
        put("emoji", emoji)
    }

    suspend fun setTopic(topic: String) = send("room:update") { put("topic", topic) }

    suspend fun setTitle(title: String) = send("room:update") { put("title", title) }

    suspend fun setOption(option: String, enabled: Boolean) = send("room:update") { put(option, enabled) }

    suspend fun setLocked(locked: Boolean) = send("room:lock") { put("locked", locked) }

    suspend fun newCode() = send("room:newcode") {}

    /** Lets everyone who was removed join again. */
    suspend fun unbanAll() = send("room:unban") {}

    suspend fun setCohost(memberId: String, cohost: Boolean) = send("room:role") {
        put("memberId", memberId)
        put("role", if (cohost) "cohost" else "guest")
    }

    suspend fun transfer(memberId: String) = send("room:transfer") { put("memberId", memberId) }

    suspend fun askControl() = send("control:ask") {}

    /** A guest without a matching source asks the host for theirs. */
    suspend fun askLink() = send("link:ask") {}

    fun clearLinkAsk() = _state.update { it.copy(linkAsk = null) }

    /** Sends a friend request, or accepts theirs. Returns the error code, or null when it went out. */
    suspend fun addFriend(memberId: String) = send("friend:add") { put("memberId", memberId) }

    fun clearControlAsk(memberId: String) = _state.update { it.copy(controlAsks = it.controlAsks - memberId) }

    suspend fun rename(name: String) = send("member:rename") { put("name", name) }

    suspend fun vote(itemId: String, up: Boolean) = send("queue:vote") {
        put("itemId", itemId)
        put("up", up)
    }

    /** The server picks one of the non-vetoed queued items at random and loads it. */
    suspend fun roulette(vetoIds: List<String> = emptyList()) = send("queue:roulette") {
        put("expectedRevision", revision())
        if (vetoIds.isNotEmpty()) put("vetoItemIds", JsonArray(vetoIds.map { JsonPrimitive(it) }))
    }

    suspend fun requestPlayback(kind: String, positionMs: Long? = null) = send("playback:request") {
        put("command", buildJsonObject {
            put("kind", kind)
            if (positionMs != null) put("positionMs", positionMs.coerceAtLeast(0))
        })
    }

    /** Host or co-host answers a guest's request; returns the server error code or null. */
    suspend fun answerPlayback(requestId: String, accept: Boolean): String? {
        val error = send("playback:answer") {
            put("requestId", requestId)
            put("accept", accept)
        }
        if (error == null || error == "NOT_FOUND") {
            _state.update { current ->
                current.copy(playbackRequests = current.playbackRequests.filterNot { it.requestId == requestId })
            }
        }
        return error
    }

    fun clearPlaybackAnswer() = _state.update { it.copy(playbackAnswer = null) }

    data class VoiceCall(val peers: List<String>, val iceServers: List<SalaIceServer>)

    /** Null when the server says no (call full, no connection). */
    suspend fun voiceJoin(): VoiceCall? = try {
        val ack = socket?.request("voice:join", buildJsonObject { })
        ack?.let {
            VoiceCall(
                peers = it["peers"]?.jsonArray?.map { peer -> peer.jsonPrimitive.content }.orEmpty(),
                iceServers = it["iceServers"]?.jsonArray?.mapNotNull { entry ->
                    val server = entry.jsonObject
                    val url = server["urls"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    SalaIceServer(url, server["username"]?.jsonPrimitive?.content, server["credential"]?.jsonPrimitive?.content)
                }.orEmpty(),
            )
        }
    } catch (_: SalaException) {
        null
    }

    suspend fun voiceLeave() = send("voice:leave") {}
    suspend fun voiceMute(muted: Boolean) = send("voice:mute") { put("muted", muted) }
    suspend fun voiceSignal(to: String, data: String) = send("voice:signal") {
        put("to", to)
        put("data", data)
    }

    suspend fun setTyping(typing: Boolean) = send("chat:typing") { put("typing", typing) }

    /**
     * Runs on the session's scope: the first snapshot swaps the screen that asked, which would cancel
     * the request halfway and drop the room.
     */
    private suspend fun enter(event: String, fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) =
        scope.async { connectAndEnter(event, fields) }.await()

    private suspend fun connectAndEnter(event: String, fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) {
        drop()
        lateinit var opened: SalaSocket
        // A socket we already let go of must not touch the state of the next room.
        opened = SalaSocket(
            url = SALAS_URL,
            onEvent = { name, payload -> scope.launch { if (socket === opened) onEvent(name, payload) } },
            onConnected = { connected -> scope.launch { if (socket === opened) onConnected(opened, connected) } },
        )
        socket = opened
        try {
            opened.connect()
            withTimeoutOrNull(10_000) { _state.first { it.connected } }
                ?: throw SalaException("OFFLINE", "Server unreachable.")
            accept(opened.request(event, buildJsonObject(fields)))
            loadHistory()
        } catch (error: Throwable) {
            if (socket === opened) drop()
            throw error
        }
    }

    /** Inside a room, "connected" means the server has us back in it, not just that the socket is up. */
    private fun onConnected(active: SalaSocket, connected: Boolean) {
        resumeJob?.cancel()
        if (!connected) {
            // A link withdrawn while we were away must not survive; the host sends it again.
            _state.update { it.copy(connected = false, sharedStream = null) }
            return
        }
        resumeJob = scope.launch {
            clock.forgetBest()
            syncClock()
            while (socket === active && !resume(active)) delay(2_000)
            repeat(2) { syncClock() }
        }
    }

    /** False when it is worth trying again. */
    private suspend fun resume(active: SalaSocket): Boolean {
        val room = _state.value.room
        val memberId = _state.value.memberId
        val token = resumeToken
        if (room == null || memberId == null || token == null) {
            _state.update { it.copy(connected = true) }
            return true
        }
        return try {
            val ack = active.request("room:resume", buildJsonObject {
                put("roomId", room.roomId)
                put("memberId", memberId)
                put("resumeToken", token)
            })
            if (socket !== active) return true
            accept(ack)
            _state.update { it.copy(connected = true) }
            loadHistory()
            true
        } catch (error: SalaException) {
            if (socket !== active) return true
            if (error.code == "INVALID_SESSION") finish(SalaNotice.Ended)
            error.code == "INVALID_SESSION"
        }
    }

    private fun onEvent(name: String, payload: JsonObject) {
        when (name) {
            "room:snapshot" -> apply(payload)
            "room:ended" -> finish(SalaNotice.Ended)
            "roulette:result" -> showDraw(payload)
            "voice:signal" -> {
                val from = payload["from"]?.jsonPrimitive?.content ?: return
                val data = payload["data"]?.jsonPrimitive?.content ?: return
                SalaVoice.onSignal(from, data)
            }
            "room:removed" -> finish(SalaNotice.Removed)
            "control:asked" -> {
                val id = payload["memberId"]?.jsonPrimitive?.content ?: return
                val name = payload["memberName"]?.jsonPrimitive?.content ?: return
                _state.update { it.copy(controlAsks = it.controlAsks + (id to name)) }
                SalaAlerts.activity?.invoke("$name pide el control", _state.value.room?.inviteCode.orEmpty())
            }
            "link:asked" -> {
                val name = payload["memberName"]?.jsonPrimitive?.content ?: return
                _state.update { it.copy(linkAsk = name) }
                SalaAlerts.activity?.invoke("$name pide tu enlace", _state.value.room?.inviteCode.orEmpty())
            }
            "stream:shared" -> _state.update { it.copy(sharedStream = payload["stream"] as? JsonObject) }
            "chat:cleared" -> _state.update { it.copy(chat = emptyList()) }
            "chat:reaction" -> {
                val id = payload["messageId"]?.jsonPrimitive?.content ?: return
                val reactions = payload["reactions"]?.let { decode<Map<String, List<String>>>(it) } ?: return
                notifyReaction(id, reactions)
                _state.value.chat.firstOrNull { it.id == id }
                    ?.let { addedReactions(it.reactions, reactions) }
                    ?.forEach(_reactions::tryEmit)
                _state.update { current ->
                    current.copy(chat = current.chat.map { if (it.id == id) it.copy(reactions = reactions) else it })
                }
            }
            "chat:message" -> {
                val message = payload["message"]?.let { decode<SalaChatMessage>(it) } ?: return
                if (isOnlyEmoji(message.text)) {
                    _videoReactions.tryEmit(message.text.trim())
                    _reactions.tryEmit(message.text.trim())
                }
                val room = _state.value.room
                if (room != null && message.memberId != _state.value.memberId) {
                    val author = room.members.firstOrNull { it.id == message.memberId }?.name.orEmpty()
                    val text = if (stickerOf(message.text) != null) "Sticker" else message.text.take(200)
                    SalaAlerts.message?.invoke(author, text, room.inviteCode)
                }
                _state.update { current ->
                    if (current.chat.any { it.id == message.id }) current
                    else current.copy(chat = (current.chat + message).takeLast(200), typing = current.typing - message.memberId)
                }
            }
            "chat:typing" -> {
                val id = payload["memberId"]?.jsonPrimitive?.content ?: return
                val memberName = payload["memberName"]?.jsonPrimitive?.content ?: return
                val typing = payload["typing"]?.jsonPrimitive?.content == "true"
                _state.update { it.copy(typing = if (typing) it.typing + (id to memberName) else it.typing - id) }
            }
            "playback:requested" -> {
                val request = decode<SalaPlaybackRequest>(payload) ?: return
                _state.update { current ->
                    current.copy(
                        playbackRequests = current.playbackRequests.filterNot { it.memberId == request.memberId } + request,
                    )
                }
                // The server forgets a request after a minute, also when someone else answered it.
                scope.launch {
                    delay(60_000)
                    _state.update { current ->
                        current.copy(playbackRequests = current.playbackRequests.filterNot { it.requestId == request.requestId })
                    }
                }
            }
            "playback:answered" -> {
                val answer = decode<SalaPlaybackAnswer>(payload) ?: return
                _state.update { it.copy(playbackAnswer = answer) }
            }
        }
    }

    /** Someone reacted to one of my messages. */
    private fun notifyReaction(messageId: String, reactions: Map<String, List<String>>) {
        val current = _state.value
        val room = current.room ?: return
        val message = current.chat.firstOrNull { it.id == messageId && it.memberId == current.memberId } ?: return
        val (emoji, who) = reactions.entries.firstNotNullOfOrNull { (emoji, ids) ->
            (ids - message.reactions[emoji].orEmpty().toSet()).firstOrNull { it != current.memberId }?.let { emoji to it }
        } ?: return
        val name = room.members.firstOrNull { it.id == who }?.name ?: return
        SalaAlerts.activity?.invoke("$name reaccionó $emoji", room.inviteCode)
    }

    private fun accept(ack: JsonObject) {
        resumeToken = ack["resumeToken"]?.jsonPrimitive?.content
        val memberId = ack["memberId"]?.jsonPrimitive?.content
        _state.update { it.copy(memberId = memberId) }
        ack["snapshot"]?.let { apply(it) }
        val room = _state.value.room
        if (room != null) writeResume("${room.roomId}\t$memberId\t$resumeToken")
    }

    /** Acks and broadcasts race, so an older version is ignored. */
    private fun apply(element: JsonElement) {
        val snapshot = decode<SalaSnapshot>(element) ?: return
        val before = _state.value.room
        if (before != null && before.roomId == snapshot.roomId && snapshot.version >= before.version) {
            val known = before.members.map { it.id }.toSet()
            snapshot.members.filter { it.id !in known && it.id != _state.value.memberId }
                .forEach { SalaAlerts.activity?.invoke("${it.name} entró", snapshot.inviteCode) }
        }
        _state.update { current ->
            val previous = current.room
            if (previous != null && (previous.roomId != snapshot.roomId || snapshot.version < previous.version)) current
            else current.copy(room = snapshot)
        }
    }

    private suspend fun loadHistory() {
        val messages = runRequest("chat:history", JsonObject(emptyMap()))?.get("messages")
        val history = messages?.let {
            runCatching {
                SalaJson.decodeFromJsonElement(ListSerializer(SalaChatMessage.serializer()), it.jsonArray)
            }.getOrNull()
        }.orEmpty()
        _state.update { current ->
            // Messages that arrived while the history was on its way stay.
            val known = history.mapTo(mutableSetOf()) { it.id }
            val merged = (history + current.chat.filterNot { it.id in known }).sortedBy { it.sentAtMs }
            current.copy(chat = merged.takeLast(200), historyLoaded = true)
        }
    }

    /** The monotonic clock stops while the phone sleeps. */
    fun resyncClock() {
        scope.launch {
            clock.forgetBest()
            repeat(3) { syncClock() }
        }
    }

    private suspend fun syncClock() {
        val sentAt = clock.mark()
        val answer = runRequest("clock:ping", JsonObject(emptyMap())) ?: return
        warnIfOld(answer["minClientBuild"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0)
        val serverMs = answer["serverTimeMs"] ?: return
        serverMs.jsonPrimitive.content.toLongOrNull()?.let { clock.addSample(it, sentAt) }
    }

    private var warnedOld = false

    /** The server names the oldest build it still works well with; said once per run. */
    private suspend fun warnIfOld(minBuild: Int) {
        if (warnedOld || minBuild <= AppVersionConfig.VERSION_CODE) return
        warnedOld = true
        NuvioToastController.show(getString(Res.string.sala_update_app))
    }

    private fun revision(): Long = _state.value.room?.playback?.revision ?: 0

    private suspend fun command(
        kind: String,
        fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {},
    ): String? = commands.withLock {
        // One at a time, so each command carries the revision the previous answer brought.
        send("playback:command") {
            put("expectedRevision", revision())
            put("command", buildJsonObject {
                put("kind", kind)
                fields()
            })
        }
    }

    /** Returns the server's error code, or null on success. */
    private suspend fun send(event: String, fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): String? =
        try {
            val active = socket ?: throw SalaException("NOT_JOINED", "No room.")
            val ack = active.request(event, buildJsonObject(fields))
            if (socket === active) ack["snapshot"]?.let { apply(it) }
            null
        } catch (error: SalaException) {
            error.code
        }

    private suspend fun runRequest(event: String, fields: JsonObject): JsonObject? =
        try {
            val active = socket
            active?.request(event, fields)?.takeIf { socket === active }
        } catch (error: CancellationException) {
            throw error
        } catch (_: SalaException) {
            null
        }

    private fun quit(event: String) {
        val current = socket ?: return
        socket = null
        resumeJob?.cancel()
        scope.launch {
            try {
                current.request(event, JsonObject(emptyMap()))
            } catch (_: SalaException) {
                // Offline: the server drops the member after its grace period.
            } finally {
                current.close()
            }
        }
        reset()
    }

    private fun showDraw(payload: JsonObject) {
        val winner = payload["item"]?.let { runCatching { SalaJson.decodeFromJsonElement(SalaQueueItem.serializer(), it) }.getOrNull() } ?: return
        val others = _state.value.room?.queue.orEmpty().filter { it.id != winner.id }.shuffled().take(4)
        val cards = (others + winner).shuffled()
        _draws.tryEmit(SalaDraw(cards, cards.indexOf(winner)))
    }

    private fun finish(notice: SalaNotice) {
        drop()
        _notices.tryEmit(notice)
    }

    private fun drop() {
        resumeJob?.cancel()
        socket?.close()
        socket = null
        reset()
    }

    private fun reset() {
        resumeToken = null
        writeResume("")
        clock.reset()
        _state.value = SalaState()
    }

    private inline fun <reified T> decode(element: JsonElement): T? =
        runCatching { SalaJson.decodeFromJsonElement<T>(element) }.getOrNull()
}

/** The emoji that someone new put on a message. */
internal fun addedReactions(before: Map<String, List<String>>, after: Map<String, List<String>>): List<String> =
    after.filter { (emoji, ids) -> ids.any { it !in before[emoji].orEmpty() } }.keys.toList()
