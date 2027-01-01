package com.nuvio.tv.core.party

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonArray
import com.nuvio.tv.ui.screens.party.SalaDraw
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal const val SALAS_URL = "https://salas.jbejarano.com"

internal data class SalaState(
    val room: SalaSnapshot? = null,
    val memberId: String? = null,
    val connected: Boolean = false,
    /** The host's shared link, as sent. */
    val sharedStream: JsonObject? = null,
    val asks: SalaAsks = SalaAsks(),
)

internal enum class SalaNotice { Ended, Removed, Accepted, Rejected }

/**
 * The one room this TV is in; the TV's part of the mobile SalaSession. State only changes on the main thread.
 */
internal object SalaSession {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val clock = PartyClock()
    private val commands = Mutex()
    private val _state = MutableStateFlow(SalaState())
    val state = _state.asStateFlow()
    private val _notices = MutableSharedFlow<SalaNotice>(extraBufferCapacity = 4)
    val notices = _notices.asSharedFlow()

    /** Chat messages as they arrive, ours included. */
    private val _draws = MutableSharedFlow<SalaDraw>(extraBufferCapacity = 1)
    /** The roulette's results, for everyone to watch. */
    val draws = _draws.asSharedFlow()

    private val _messages = MutableSharedFlow<SalaChatMessage>(extraBufferCapacity = 16)
    val messages = _messages.asSharedFlow()
    private val _reactions = MutableSharedFlow<Pair<String, Map<String, List<String>>>>(extraBufferCapacity = 16)
    /** A message's reactions changed: its id and who reacted with what. */
    val reactions = _reactions.asSharedFlow()

    private var socket: SalaSocket? = null
    private var resumeToken: String? = null
    private var resumeJob: Job? = null

    /** Proves room membership to the server's HTTP routes; empty when out of a room. */
    val authorization: String
        get() {
            val room = _state.value.room ?: return ""
            return "Bearer ${room.roomId}.${_state.value.memberId ?: return ""}.${resumeToken ?: return ""}"
        }

    /** Set at start-up: room, member and token on three tab-separated fields, "" when out. */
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

    fun inviteLink(code: String): String = "$SALAS_URL/join/$code"

    suspend fun create(name: String, clientId: String, avatar: String?) = enter("room:create") {
        put("name", name)
        put("clientId", clientId)
        if (avatar != null) put("avatar", avatar)
    }

    suspend fun join(code: String, name: String, clientId: String, avatar: String?) = enter("room:join") {
        put("inviteCode", code)
        put("name", name)
        put("clientId", clientId)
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

    fun leave() = quit("room:leave")

    fun end() = quit("room:end")

    suspend fun setShared(shared: Boolean) = send("room:control") { put("mode", if (shared) "shared" else "host") }

    suspend fun kick(memberId: String) = send("room:kick") { put("memberId", memberId) }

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
        if (clock.isSynced) put("atMs", atMs)
    }

    /** The video finished: the server takes the next one from the queue. */
    suspend fun ended() = command("ended") {}

    suspend fun setDuration(durationMs: Long) = command("duration") { put("durationMs", durationMs) }

    suspend fun setStatus(status: String, behindMs: Long?, contentKey: String?) = send("member:status") {
        put("status", status)
        if (behindMs != null) put("behindMs", behindMs)
        if (contentKey != null) put("contentKey", contentKey.take(200))
    }

    /** Host only; `null` stops sharing. */
    suspend fun shareStream(stream: JsonObject?) = send("stream:share") { put("stream", stream ?: JsonNull) }

    suspend fun vote(itemId: String) = send("queue:vote") {
        put("itemId", itemId)
        put("up", true)
    }

    suspend fun setOption(option: String, enabled: Boolean) = send("room:update") { put(option, enabled) }

    suspend fun moveInQueue(itemId: String, toIndex: Int) = send("queue:move") {
        put("itemId", itemId)
        put("toIndex", toIndex)
    }

    suspend fun setText(field: String, value: String) = send("room:update") { put(field, value) }

    suspend fun removeFromQueue(itemId: String) = send("queue:remove") { put("itemId", itemId) }

    /** Moves the item to the front and takes it. */
    suspend fun playNow(itemId: String): String? = send("queue:move") {
        put("itemId", itemId)
        put("toIndex", 0)
    } ?: send("queue:next") { put("expectedRevision", revision()) }

    /** The server picks one of the non-vetoed queued items at random and loads it. */
    suspend fun roulette(vetoIds: List<String>) = send("queue:roulette") {
        put("expectedRevision", revision())
        if (vetoIds.isNotEmpty()) put("vetoItemIds", JsonArray(vetoIds.map { JsonPrimitive(it) }))
    }

    /** Joins the call. Returns who is already in it and the relay servers, or null when the server says no. */
    suspend fun voiceJoin(): Pair<List<String>, List<JsonObject>>? = try {
        val ack = socket?.request("voice:join", buildJsonObject { })
        ack?.let {
            ack["snapshot"]?.let { snapshot -> apply(snapshot) }
            val peers = (it["peers"] as? JsonArray)?.map { peer -> peer.jsonPrimitive.content }.orEmpty()
            peers to (it["iceServers"] as? JsonArray)?.mapNotNull { server -> server as? JsonObject }.orEmpty()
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

    suspend fun setCohost(memberId: String) = send("room:role") {
        put("memberId", memberId)
        put("role", "cohost")
    }

    suspend fun answerPlayback(requestId: String, accept: Boolean) {
        dropPlaybackRequest(requestId)
        send("playback:answer") {
            put("requestId", requestId)
            put("accept", accept)
        }
    }

    fun clearControlAsk(memberId: String) = updateAsks { it.copy(control = it.control - memberId) }

    fun clearLinkAsk() = updateAsks { it.copy(link = null) }

    private fun dropPlaybackRequest(requestId: String) =
        updateAsks { asks -> asks.copy(playback = asks.playback.filterNot { it.requestId == requestId }) }

    private fun updateAsks(transform: (SalaAsks) -> SalaAsks) = _state.update { it.copy(asks = transform(it.asks)) }

    suspend fun enqueue(media: SalaMedia, title: String, meta: SalaMeta?) = send("queue:add") {
        put("media", SalaJson.encodeToJsonElement(media))
        put("title", title)
        if (meta != null) put("meta", SalaJson.encodeToJsonElement(meta))
    }

    suspend fun setLocked(locked: Boolean) = send("room:lock") { put("locked", locked) }

    suspend fun newCode() = send("room:newcode") {}

    suspend fun unbanAll() = send("room:unban") {}

    suspend fun transfer(memberId: String) = send("room:transfer") { put("memberId", memberId) }

    suspend fun setRole(memberId: String, cohost: Boolean) = send("room:role") {
        put("memberId", memberId)
        put("role", if (cohost) "cohost" else "guest")
    }

    suspend fun rename(name: String) = send("member:rename") { put("name", name) }

    suspend fun askControl() = send("control:ask") {}

    suspend fun askLink() = send("link:ask") {}

    suspend fun requestPlayback(kind: String) = send("playback:request") {
        put("command", buildJsonObject { put("kind", kind) })
    }

    suspend fun addFriend(memberId: String) = send("friend:add") { put("memberId", memberId) }

    suspend fun sendChat(text: String) = send("chat:send") { put("text", text) }

    /** On the session's scope: leaving the screen that asked must not drop the room halfway. */
    private suspend fun enter(event: String, fields: JsonObjectBuilder.() -> Unit) =
        scope.async { connectAndEnter(event, fields) }.await()

    private suspend fun connectAndEnter(event: String, fields: JsonObjectBuilder.() -> Unit) {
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
        } catch (error: Throwable) {
            if (socket === opened) drop()
            throw error
        }
    }

    /** Inside a room, "connected" means the server has us back in it, not just that the socket is up. */
    private fun onConnected(active: SalaSocket, connected: Boolean) {
        resumeJob?.cancel()
        if (!connected) {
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
                TvVoice.onSignal(from, data)
            }
            "room:removed" -> finish(SalaNotice.Removed)
            "stream:shared" -> _state.update { it.copy(sharedStream = payload["stream"] as? JsonObject) }
            "control:asked" -> {
                val id = payload["memberId"]?.jsonPrimitive?.content ?: return
                val name = payload["memberName"]?.jsonPrimitive?.content ?: return
                updateAsks { it.copy(control = it.control + (id to name)) }
            }
            "link:asked" -> payload["memberName"]?.jsonPrimitive?.content?.let { name -> updateAsks { it.copy(link = name) } }
            "playback:requested" -> {
                val request = decode<SalaPlaybackRequest>(payload) ?: return
                updateAsks { asks -> asks.copy(playback = asks.playback.filterNot { it.memberId == request.memberId } + request) }
                // The server forgets a request after a minute.
                scope.launch {
                    delay(60_000)
                    dropPlaybackRequest(request.requestId)
                }
            }
            "playback:answered" -> _notices.tryEmit(
                if (payload["accepted"]?.jsonPrimitive?.content == "true") SalaNotice.Accepted else SalaNotice.Rejected,
            )
            "chat:reaction" -> {
                val id = payload["messageId"]?.jsonPrimitive?.content ?: return
                val reactions = payload["reactions"]?.let { decode<Map<String, List<String>>>(it) } ?: return
                _reactions.tryEmit(id to reactions)
            }
            "chat:message" -> payload["message"]?.let { decode<SalaChatMessage>(it) }?.let(_messages::tryEmit)
        }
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
        _state.update { current ->
            val previous = current.room
            if (previous != null && (previous.roomId != snapshot.roomId || snapshot.version < previous.version)) current
            else current.copy(room = snapshot)
        }
    }

    private suspend fun syncClock() {
        val sentAt = clock.mark()
        val answer = runRequest("clock:ping") ?: return
        answer["serverTimeMs"]?.jsonPrimitive?.content?.toLongOrNull()?.let { clock.addSample(it, sentAt) }
    }

    private fun revision(): Long = _state.value.room?.playback?.revision ?: 0

    // One at a time, so each command carries the revision the previous answer brought.
    private suspend fun command(kind: String, fields: JsonObjectBuilder.() -> Unit): String? = commands.withLock {
        send("playback:command") {
            put("expectedRevision", revision())
            put("command", buildJsonObject {
                put("kind", kind)
                fields()
            })
        }
    }

    /** Returns the server's error code, or null on success. */
    private suspend fun send(event: String, fields: JsonObjectBuilder.() -> Unit): String? =
        try {
            val active = socket ?: throw SalaException("NOT_JOINED", "No room.")
            val ack = active.request(event, buildJsonObject(fields))
            if (socket === active) ack["snapshot"]?.let { apply(it) }
            null
        } catch (error: SalaException) {
            error.code
        }

    private suspend fun runRequest(event: String): JsonObject? =
        try {
            val active = socket
            active?.request(event, JsonObject(emptyMap()))?.takeIf { socket === active }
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
