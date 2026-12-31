package com.nuvio.app.features.party

import com.nuvio.app.features.player.AluvioPlayback
import co.touchlab.kermit.Logger
import com.nuvio.app.features.party.salas.NO_PARTY_MEDIA
import com.nuvio.app.features.party.salas.SalaException
import com.nuvio.app.features.party.salas.SalaNotice
import com.nuvio.app.features.party.salas.SalaSession
import com.nuvio.app.features.party.salas.SalaState
import com.nuvio.app.features.party.salas.salaUserAvatar
import com.nuvio.app.features.party.salas.salaUserName
import com.nuvio.app.features.party.salas.toPartyMedia
import com.nuvio.app.features.party.salas.toSalaMedia
import com.nuvio.app.features.party.salas.toSalaMeta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * What Nuvio's player knows as a watch party, backed by the one [SalaSession].
 * Playback is what the server says, except while our own change is still on its way.
 */
object PartyRepository {
    private val log = Logger.withTag("Party")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PartyUiState())
    val state: StateFlow<PartyUiState> = _state.asStateFlow()

    private val _playback = MutableStateFlow<PartyPlayback?>(null)
    val playback: StateFlow<PartyPlayback?> = _playback.asStateFlow()

    private val _events = MutableSharedFlow<PartyEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<PartyEvent> = _events.asSharedFlow()

    private val _notices = MutableSharedFlow<PartyNotice>(extraBufferCapacity = 8)
    val notices: SharedFlow<PartyNotice> = _notices.asSharedFlow()

    private val _sharedStream = MutableStateFlow<PartyStream?>(null)
    val sharedStream: StateFlow<PartyStream?> = _sharedStream.asStateFlow()

    private val _available = MutableStateFlow(true)
    val available: StateFlow<Boolean> = _available.asStateFlow()

    private data class LocalStatus(
        val status: PartyMemberStatus,
        val mediaKey: String?,
        val behindMs: Long?,
        val durationMs: Long?,
    )

    private var pending: PartyPlayback? = null
    private var sharing = false
    private var sentStream: PartyStream? = null
    private var shareOnceKey: String? = null
    private var localStatus: LocalStatus? = null
    private var publishedDuration: Pair<String, Long>? = null
    private var statusJob: Job? = null
    private var chatRoomId: String? = null
    private val seenChat = mutableSetOf<String>()
    private var unstartedRevision: Long? = null
    private var coordinator: Job? = null
    private var waitStartedAt: TimeMark? = null
    private var resumedAt: TimeMark? = null
    private val ignoredWaiting = mutableSetOf<String>()

    init {
        scope.launch { SalaSession.state.collect(::apply) }
        scope.launch {
            SalaSession.notices.collect { notice ->
                _events.tryEmit(if (notice == SalaNotice.Removed) PartyEvent.Removed else PartyEvent.Ended)
            }
        }
    }

    val canUse: Boolean
        get() = true

    fun nowMs(): Long = SalaSession.nowMs()

    suspend fun create(media: PartyMedia): PartyError? {
        // An addon that uses links as ids cannot be shared with the room.
        val salaMedia = media.toSalaMedia() ?: return PartyError.Unavailable
        return start {
            SalaSession.create(salaUserName(), salaUserAvatar())
            val failed = SalaSession.load(salaMedia, media.toSalaMeta()) != null && SalaSession.load(salaMedia) != null
            if (failed) {
                SalaSession.end()
                throw SalaException("INTERNAL", "Could not load the video.")
            }
            // The position is still unknown: the player publishes it once it is ready.
            unstartedRevision = SalaSession.state.value.room?.playback?.revision
            apply(SalaSession.state.value)
        }
    }

    suspend fun join(code: String): PartyError? = start {
        SalaSession.join(normalizePartyCode(code), salaUserName(), salaUserAvatar())
    }

    suspend fun preview(code: String): PartyPreview =
        try {
            val preview = SalaSession.preview(normalizePartyCode(code))
            if (preview["exists"]?.jsonPrimitive?.boolean != true) {
                PartyPreview(error = "party_not_found")
            } else {
                PartyPreview(
                    members = preview["memberCount"]?.jsonPrimitive?.int ?: 0,
                    maxMembers = preview["maxMembers"]?.jsonPrimitive?.int ?: 0,
                )
            }
        } catch (error: SalaException) {
            PartyPreview(error = "network")
        }

    fun leave() = SalaSession.leave()

    fun end() = SalaSession.end()

    fun removeMember(memberId: String) {
        scope.launch { SalaSession.kick(memberId) }
    }

    fun setHostOnly(enabled: Boolean) {
        scope.launch { SalaSession.setShared(!enabled) }
    }

    fun setSharing(enabled: Boolean) {
        if (_state.value.party?.isHost != true || sharing == enabled) return
        sharing = enabled
        updateParty { it.copy(sharing = enabled) }
        if (!enabled) {
            sentStream = null
            scope.launch { SalaSession.shareStream(null) }
        }
    }

    /** A guest asked for the link: share it for what is playing now, not for what comes after. */
    fun shareCurrentOnce() {
        val party = _state.value.party ?: return
        if (sharing) {
            sendStream()
            return
        }
        shareOnceKey = party.media.key
        setSharing(true)
    }

    fun shareStream(stream: PartyStream?) {
        if (_state.value.party?.isHost != true || !sharing || stream == sentStream) return
        // "Once" means the link that was asked for, not whatever the host switches to next.
        if (shareOnceKey != null && sentStream != null && stream?.url != sentStream?.url) {
            shareOnceKey = null
            setSharing(false)
            return
        }
        sentStream = stream
        sendStream()
    }

    private fun sendStream() {
        val stream = sentStream
        val json = stream?.let { PartyApi.json.encodeToJsonElement(PartyStream.serializer(), it).jsonObject }
        scope.launch {
            // Forgetting a failed send lets the next one through.
            if (SalaSession.shareStream(json) != null && sentStream === stream) sentStream = null
        }
    }

    fun publishPlayback(paused: Boolean, positionMs: Long, rate: Float) =
        publish(paused, positionMs, rate, waiting = false)

    private fun publish(paused: Boolean, positionMs: Long, rate: Float, waiting: Boolean) {
        val party = _state.value.party ?: return
        if (!party.canControl) return
        val current = _playback.value
        val next = PartyPlayback(
            seq = (current?.seq ?: SalaSession.state.value.room?.playback?.revision ?: 0L) + 1L,
            memberId = party.memberId,
            paused = paused,
            positionMs = positionMs.coerceAtLeast(0L),
            rate = rate.coerceIn(0.25f, 4f),
            at = nowMs(),
            mediaKey = party.media.key,
            waiting = waiting,
        )
        if (current?.paused == true && !paused) markResumed(party, current)
        if (!waiting) waitStartedAt = null
        pending = next
        unstartedRevision = null
        _playback.value = next
        scope.launch {
            val error = SalaSession.sync(next.positionMs, !paused, next.rate, waiting, next.at)
            if (error != null) log.i { "Sync rejected: $error" }
            if (pending === next) {
                pending = null
                apply(SalaSession.state.value)
            }
        }
    }

    fun publishMedia(media: PartyMedia, positionMs: Long) {
        val party = _state.value.party ?: return
        if (!party.isHost) return
        val salaMedia = media.toSalaMedia() ?: return
        val meta = media.toSalaMeta()
        val current = SalaSession.state.value.room?.playback
        // Comparing what would be sent: the player's copy always carries more than the room's.
        if (current?.media == salaMedia && current.meta?.source == meta.source) return
        val sameContent = media.key == party.media.key
        val playing = if (sameContent) current?.playing == true else true
        val position = if (sameContent) _playback.value?.let { PartySync.expectedPositionMs(it, nowMs()) } ?: positionMs else positionMs
        scope.launch {
            if (SalaSession.load(salaMedia, meta, position, playing) != null) {
                SalaSession.load(salaMedia, positionMs = position, playing = playing)
            }
        }
    }

    fun setLocalStatus(status: PartyMemberStatus, mediaKey: String?, behindMs: Long? = null, durationMs: Long? = null) {
        val party = _state.value.party ?: return
        val next = LocalStatus(status, mediaKey, behindMs, durationMs)
        if (next == localStatus) return
        localStatus = next
        if (status == PartyMemberStatus.Ready) ignoredWaiting.remove(party.memberId)
        statusJob?.cancel()
        statusJob = scope.launch {
            delay(250)
            SalaSession.setStatus(status.name.lowercase(), behindMs, encodePartyContentKey(mediaKey, durationMs))
        }
    }

    /** S-34: the host's real duration is the room's reference version. */
    fun publishDuration(durationMs: Long) {
        val party = _state.value.party ?: return
        if (!party.isHost || durationMs <= 0L) return
        val playback = SalaSession.state.value.room?.playback ?: return
        if (playback.media == null) return
        if (playback.durationMs != null && kotlin.math.abs(playback.durationMs - durationMs) < DURATION_UPDATE_STEP_MS) return
        val key = party.media.key to durationMs
        if (publishedDuration == key) return
        publishedDuration = key
        scope.launch {
            val error = SalaSession.setDuration(durationMs)
            if (error != null && publishedDuration == key) publishedDuration = null
        }
    }

    private suspend fun start(request: suspend () -> Unit): PartyError? {
        if (_state.value.busy) return null
        _state.update { it.copy(busy = true) }
        return try {
            request()
            apply(SalaSession.state.value)
            null
        } catch (error: SalaException) {
            when (error.code) {
                "INVALID_INVITE", "INVALID_INPUT" -> PartyError.NotFound
                "CAPACITY" -> PartyError.Full
                "BANNED", "LOCKED" -> PartyError.Removed
                "RATE_LIMIT" -> PartyError.RateLimited
                else -> PartyError.Network
            }
        } finally {
            _state.update { it.copy(busy = false) }
        }
    }

    private fun apply(sala: SalaState) {
        val room = sala.room
        val memberId = sala.memberId
        val previous = _state.value.party
        if (room == null || memberId == null) {
            if (previous != null) stop()
            return
        }
        val media = room.playback.toPartyMedia()
        val party = ActiveParty(
            id = room.roomId,
            code = room.inviteCode,
            memberId = memberId,
            hostMemberId = room.hostId,
            members = room.members.map { member ->
                PartyMember(
                    id = member.id,
                    displayName = member.name,
                    avatarUrl = member.avatar?.takeIf { it.startsWith("https://") },
                )
            },
            presence = room.members.filter { it.connected }.associate { member ->
                val (contentMediaKey, contentDurationMs) = decodePartyContentKey(member.contentKey)
                member.id to PartyPresence(
                    memberId = member.id,
                    status = PartyMemberStatus.entries.firstOrNull { it.name.equals(member.status, true) }
                        ?: PartyMemberStatus.Browsing,
                    mediaKey = contentMediaKey,
                    behindMs = member.behindMs,
                    durationMs = contentDurationMs,
                )
            },
            media = media,
            maxMembers = 8,
            connected = sala.connected,
            // A cohost controls even when the rest cannot.
            hostOnly = room.controlMode == "host" && room.members.none { it.id == memberId && it.role == "cohost" },
            sharing = sharing && room.hostId == memberId,
            durationMs = room.playback.durationMs,
        )
        val joined = previous == null || previous.id != party.id
        // What we told the server before a reconnect may never have arrived.
        val reconnected = !joined && previous?.connected == false && party.connected
        if (reconnected) localStatus?.let { saved ->
            localStatus = null
            setLocalStatus(saved.status, saved.mediaKey, saved.behindMs, saved.durationMs)
        }
        _state.update { it.copy(party = party) }
        if (reconnected && sharing && party.isHost) sendStream()
        if (joined) enter(party)
        else announce(previous!!, party, room.playback.by)
        applyPlayback(party, sala, notify = !joined)
        applyStream(party, sala)
        applyChat(sala)
    }

    private fun enter(party: ActiveParty) {
        ignoredWaiting.clear()
        waitStartedAt = null
        resumedAt = null
        localStatus = null
        pending = null
        sharing = AluvioPlayback.state.value.shareLink
        shareOnceKey = null
        if (sharing && party.isHost) updateParty { it.copy(sharing = true) }
        sentStream = null
        publishedDuration = null
        _playback.value = null
        coordinator?.cancel()
        coordinator = scope.launch { coordinate() }
    }

    private fun announce(previous: ActiveParty, party: ActiveParty, by: String?) {
        party.members.filter { it.id != party.memberId && previous.member(it.id) == null }.forEach {
            _events.tryEmit(PartyEvent.MemberJoined(it.displayName))
        }
        // Someone back from a drop lost the link too.
        if (sharing && party.isHost && (party.presence.keys - previous.presence.keys - party.memberId).isNotEmpty()) sendStream()
        previous.members.filter { party.member(it.id) == null }.forEach {
            _events.tryEmit(PartyEvent.MemberLeft(it.displayName))
        }
        if (previous.media.key != party.media.key) {
            if (shareOnceKey != null && shareOnceKey != party.media.key) {
                shareOnceKey = null
                setSharing(false)
            }
            ignoredWaiting.clear()
            waitStartedAt = null
            if (party.media != NO_PARTY_MEDIA && by != party.memberId) _events.tryEmit(PartyEvent.MediaChanged(party.media))
        }
        if (previous.hostOnly != party.hostOnly && !party.isHost) _events.tryEmit(PartyEvent.ControlChanged(party.hostOnly))
    }

    private fun applyPlayback(party: ActiveParty, sala: SalaState, notify: Boolean) {
        if (pending != null) return
        val server = sala.room?.playback ?: return
        if (server.media == null || server.revision == unstartedRevision) {
            _playback.value = null
            return
        }
        val current = _playback.value
        val next = PartyPlayback(
            seq = server.revision,
            memberId = server.by ?: party.hostMemberId,
            paused = !server.playing,
            positionMs = server.positionMs,
            rate = server.rate,
            at = server.anchorServerMs,
            mediaKey = party.media.key,
            waiting = server.waiting,
        )
        if (next == current) return
        if (current?.paused == true && !next.paused) markResumed(party, current)
        _playback.value = next
        if (!notify || next.memberId == party.memberId || current == null) return
        val action = PartySync.actionOf(current, next) ?: return
        val name = party.member(next.memberId)?.displayName ?: return
        _notices.tryEmit(PartyNotice(name, action, next.positionMs, next.rate))
    }

    private fun applyStream(party: ActiveParty, sala: SalaState) {
        if (party.isHost) return
        _sharedStream.value = sala.sharedStream
            ?.let { runCatching { PartyApi.json.decodeFromJsonElement(PartyStream.serializer(), it as JsonObject) }.getOrNull() }
            ?.takeIf { isShareableStreamUrl(it.url) && it.mediaKey == party.media.key }
    }

    private fun applyChat(sala: SalaState) {
        val party = _state.value.party ?: return
        // Started only with the history in, so old messages do not count as unread.
        if (!sala.historyLoaded) return
        if (chatRoomId != party.id) {
            chatRoomId = party.id
            seenChat.clear()
            sala.chat.forEach { seenChat += it.id }
            PartyChat.start(PartyChatRoom(party.id, party.memberId, party.members))
            return
        }
        sala.chat.filter { seenChat.add(it.id) }.forEach {
            PartyChat.receive(PartyApi.json.encodeToJsonElement(PartyChatPayload.serializer(), PartyApi.payload(it)).jsonObject)
        }
    }

    private fun stop() {
        coordinator?.cancel()
        coordinator = null
        statusJob?.cancel()
        statusJob = null
        chatRoomId = null
        seenChat.clear()
        pending = null
        sharing = false
        sentStream = null
        publishedDuration = null
        unstartedRevision = null
        _playback.value = null
        _sharedStream.value = null
        _state.value = PartyUiState()
        PartyChat.stop()
    }

    private fun markResumed(party: ActiveParty, paused: PartyPlayback) {
        resumedAt = TimeSource.Monotonic.markNow()
        if (paused.waiting) ignoredWaiting += PartySync.waitingMemberIds(party, emptySet())
    }

    /** One member pauses the group while somebody loads, and resumes it. */
    private suspend fun coordinate() {
        while (true) {
            delay(COORDINATOR_TICK)
            val party = _state.value.party ?: return
            if (!party.connected || !party.canControl || PartySync.coordinatorId(party) != party.memberId) {
                waitStartedAt = null
                continue
            }
            val playback = _playback.value ?: continue
            // Whoever finished loading can hold the group again next time.
            ignoredWaiting.retainAll(PartySync.waitingMemberIds(party, emptySet()).toSet())
            val waiting = PartySync.waitingMemberIds(party, ignoredWaiting)
            if (!playback.paused) {
                val graceOver = resumedAt?.let { it.elapsedNow() > RESUME_GRACE } ?: true
                if (waiting.isNotEmpty() && graceOver) {
                    publish(true, PartySync.expectedPositionMs(playback, nowMs()), playback.rate, waiting = true)
                    waitStartedAt = TimeSource.Monotonic.markNow()
                }
            } else if (playback.waiting) {
                val started = waitStartedAt ?: TimeSource.Monotonic.markNow().also { waitStartedAt = it }
                if (waiting.isEmpty() || started.elapsedNow() > WAIT_LIMIT) {
                    ignoredWaiting += waiting
                    publish(false, playback.positionMs, playback.rate, waiting = false)
                }
            }
        }
    }

    private fun updateParty(transform: (ActiveParty) -> ActiveParty) {
        _state.update { state -> state.party?.let { state.copy(party = transform(it)) } ?: state }
    }

    private val COORDINATOR_TICK = 0.5.seconds
    private val RESUME_GRACE = 3.seconds
    private val WAIT_LIMIT = 15.seconds
    private const val DURATION_UPDATE_STEP_MS = 1_000L
}

fun normalizePartyCode(input: String): String =
    input.uppercase().filter { it in PARTY_CODE_ALPHABET }

fun isValidPartyCode(input: String): Boolean = normalizePartyCode(input).length == PARTY_CODE_LENGTH

fun formatPartyCode(code: String): String =
    normalizePartyCode(code).let { if (it.length == PARTY_CODE_LENGTH) "${it.take(4)} ${it.drop(4)}" else it }

fun partyInviteLink(code: String): String = SalaSession.inviteLink(code)

const val PARTY_CODE_LENGTH = 8
private const val PARTY_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
