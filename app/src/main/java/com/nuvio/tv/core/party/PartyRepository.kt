package com.nuvio.tv.core.party

import android.content.Context
import android.util.Log
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.domain.model.AuthState
import java.security.MessageDigest
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.nuvio.tv.core.sync.SyncClientIdentity
import com.nuvio.tv.data.remote.supabase.AvatarRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * What Nuvio's player knows as a watch party, backed by the one [SalaSession].
 * Playback is what the server says, except while our own change is still on its way.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class PartyRepository @Inject constructor(
    private val profileManager: ProfileManager,
    private val avatarRepository: AvatarRepository,
    private val syncClientIdentity: SyncClientIdentity,
    private val authManager: AuthManager,
    @ApplicationContext context: Context,
) {
    private val saved = context.getSharedPreferences("aluvio_sala", Context.MODE_PRIVATE)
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

    val profile: StateFlow<PartyProfile> = combine(profileManager.profiles, profileManager.activeProfileId) { profiles, activeId ->
        profiles.firstOrNull { it.id == activeId }
    }.mapLatest { profile ->
        PartyProfile(
            name = profile?.name.orEmpty(),
            imageUrl = profile?.avatarUrl?.takeIf { it.isNotBlank() }
                ?: profile?.avatarId?.let { id ->
                    avatarRepository.getAvatarImageUrl(id, runCatching { avatarRepository.getAvatarCatalog() }.getOrDefault(emptyList()))
                },
            color = profile?.avatarColorHex,
        )
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), PartyProfile(name = "", imageUrl = null, color = null))

    /** Live chat for the player overlay, ours included. */
    val messages: SharedFlow<SalaChatMessage>
        get() = SalaSession.messages

    fun sendReaction(emoji: String) {
        scope.launch { SalaSession.sendChat(emoji) }
    }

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
    private var unstartedRevision: Long? = null
    private var coordinator: Job? = null
    private var waitStartedAt: TimeMark? = null
    private var resumedAt: TimeMark? = null
    private val ignoredWaiting = mutableSetOf<String>()

    private val _asks = MutableStateFlow(SalaAsks())
    val asks: StateFlow<SalaAsks> = _asks.asStateFlow()

    private val _recents = MutableStateFlow(recentRooms(saved.getString("recents", "").orEmpty()))
    /** The last rooms this TV was in, newest first, as code and title. */
    val recents: StateFlow<List<Pair<String, String>>> = _recents.asStateFlow()

    private fun saveRecents(list: List<Pair<String, String>>) {
        _recents.value = list
        saved.edit().putString("recents", list.joinToString("\n") { "${it.first}\t${it.second}" }).apply()
    }

    private fun remember(code: String, title: String) {
        val entry = code to title.replace('\t', ' ').replace('\n', ' ')
        val list = (listOf(entry) + _recents.value.filterNot { it.first == code }).take(5)
        if (list != _recents.value) saveRecents(list)
    }

    fun forgetRecent(code: String) = saveRecents(_recents.value.filterNot { it.first == code })

    fun answerControl(memberId: String, accept: Boolean) {
        SalaSession.clearControlAsk(memberId)
        if (accept) scope.launch { SalaSession.setCohost(memberId) }
    }

    fun answerLink(accept: Boolean) {
        SalaSession.clearLinkAsk()
        if (!accept) return
        val party = _state.value.party ?: return
        if (sharing) sendStream() else {
            // Only what is playing now, not what comes after.
            shareOnceKey = party.media.key
            setSharing(true)
        }
    }

    fun answerPlayback(requestId: String, accept: Boolean) {
        scope.launch { SalaSession.answerPlayback(requestId, accept) }
    }

    init {
        scope.launch { SalaSession.state.collect(::apply) }
        // Reopening the app gets back in while the server still holds the place (2 minutes).
        GroupYouTube.skipSponsorsForRoom = saved.getBoolean("room_sponsors", true)
        SalaSession.readResume = { saved.getString("resume", "").orEmpty() }
        SalaSession.writeResume = { saved.edit().putString("resume", it).apply() }
        scope.launch { SalaSession.restore() }
        // The phone finds this TV's room through these beats.
        scope.launch {
            state.map { it.party != null }.distinctUntilChanged().collectLatest { inRoom ->
                while (inRoom) {
                    refreshFriends()
                    delay(60_000)
                }
            }
        }
        scope.launch {
            SalaSession.notices.collect { notice ->
                _events.tryEmit(
                    when (notice) {
                        SalaNotice.Ended -> PartyEvent.Ended
                        SalaNotice.Removed -> PartyEvent.Removed
                        SalaNotice.Accepted -> PartyEvent.RequestAnswered(true)
                        SalaNotice.Rejected -> PartyEvent.RequestAnswered(false)
                    },
                )
            }
        }
    }

    /** Rooms need no account. */
    val canUse: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()

    fun refreshAvailability() = Unit

    fun nowMs(): Long = SalaSession.nowMs()

    suspend fun create(media: PartyMedia): PartyError? {
        // An addon that uses links as ids cannot be shared with the room.
        val salaMedia = media.toSalaMedia() ?: return PartyError.Unavailable
        return start {
            createRoom()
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

    /** A room with nothing yet: the phone joins by QR and then someone picks what to watch. */
    suspend fun createEmpty(): PartyError? = start { createRoom() }

    private suspend fun createRoom() = SalaSession.create(userName(), syncClientIdentity.currentClientId(), userAvatar())

    private fun userName(): String =
        profileManager.activeProfile?.name?.trim()?.takeIf { it.isNotEmpty() }?.take(40) ?: "Aluvio"

    private suspend fun userAvatar(): String? = profileManager.activeProfile
        ?.let { avatarRepository.shareableImageUrl(it) }
        ?.takeIf { it.startsWith("https://") && it.length <= 300 && '?' !in it }

    val friends: StateFlow<SalaSocialState>
        get() = SalaFriends.state

    suspend fun refreshFriends(): Boolean = social("hello") {
        put("name", userName())
        put("inRoom", _state.value.party != null)
        accountLink()?.let { put("account", it) }
    }

    /** Same on the phone and the TV: one account and profile, never sent in clear. */
    private fun accountLink(): String? {
        val account = authManager.authState.value as? AuthState.FullAccount ?: return null
        return MessageDigest.getInstance("SHA-256")
            .digest(com.aluvio.salas.accountLinkSource(account.userId, profileManager.activeProfileId.value).encodeToByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    suspend fun answerFriend(id: String, accept: Boolean): Boolean = social("answer") {
        put("id", id)
        put("accept", accept)
    }

    suspend fun removeFriend(id: String): Boolean = social("remove") { put("id", id) }

    suspend fun inviteFriend(id: String, code: String): Boolean = social("invite") {
        put("id", id)
        put("inviteCode", code)
    }

    suspend fun addFriend(memberId: String): Boolean = SalaSession.addFriend(memberId) == null

    fun dismissInvite() = SalaFriends.dismissInvite()

    private suspend fun social(action: String, fields: JsonObjectBuilder.() -> Unit): Boolean =
        SalaFriends.call(syncClientIdentity.currentClientId(), action, fields)

    suspend fun join(code: String): PartyError? = start {
        SalaSession.join(normalizePartyCode(code), userName(), syncClientIdentity.currentClientId(), userAvatar())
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
        val json = stream?.let { SalaJson.encodeToJsonElement(PartyStream.serializer(), it).jsonObject }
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
            if (error != null) Log.i("Party", "Sync rejected: $error")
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
            // The phone reads the length from the end of the key; the server cuts keys at 200.
            val key = mediaKey?.let { key ->
                val withLength = if (durationMs != null) "$key|dur=$durationMs" else key
                withLength.takeIf { it.length <= 200 } ?: key
            }
            SalaSession.setStatus(status.name.lowercase(), behindMs, key)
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
                    person = member.person,
                    avatarUrl = member.avatar?.takeIf { it.startsWith("https://") },
                )
            },
            presence = room.members.filter { it.connected }.associate { member ->
                member.id to PartyPresence(
                    memberId = member.id,
                    status = PartyMemberStatus.entries.firstOrNull { it.name.equals(member.status, true) }
                        ?: PartyMemberStatus.Browsing,
                    // The phone appends its duration to the key.
                    mediaKey = member.contentKey?.substringBefore("|dur="),
                    durationMs = member.contentKey?.substringAfter("|dur=", "")?.toLongOrNull(),
                    behindMs = member.behindMs,
                )
            },
            media = media,
            durationMs = room.playback.durationMs,
            maxMembers = 8,
            connected = sala.connected,
            // A cohost controls even when the rest cannot.
            hostOnly = room.controlMode == "host" && room.members.none { it.id == memberId && it.role == "cohost" },
            sharing = sharing && room.hostId == memberId,
            inviteLink = SalaSession.inviteLink(room.inviteCode),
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
        _asks.value = sala.asks
        remember(party.code, room.title?.takeIf { it.isNotBlank() } ?: media.title)
        room.playback.takeIf { it.playing }?.let { playing ->
            val title = playing.meta?.title ?: return@let
            SalaDiary.record(
                saved, party.code, title, playing.meta.episodeTitle, System.currentTimeMillis(),
                room.members.filter { it.connected }.map { it.name },
            )
        }
    }

    private fun enter(party: ActiveParty) {
        ignoredWaiting.clear()
        waitStartedAt = null
        resumedAt = null
        localStatus = null
        pending = null
        sharing = false
        shareOnceKey = null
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
            ?.let { runCatching { SalaJson.decodeFromJsonElement(PartyStream.serializer(), it as JsonObject) }.getOrNull() }
            ?.takeIf { isShareableStreamUrl(it.url) && it.mediaKey == party.media.key }
    }

    private fun stop() {
        coordinator?.cancel()
        coordinator = null
        statusJob?.cancel()
        statusJob = null
        pending = null
        sharing = false
        sentStream = null
        publishedDuration = null
        unstartedRevision = null
        _playback.value = null
        _sharedStream.value = null
        _asks.value = SalaAsks()
        _state.value = PartyUiState()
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

    private companion object {
        val COORDINATOR_TICK = 0.5.seconds
        val RESUME_GRACE = 3.seconds
        val WAIT_LIMIT = 15.seconds
        const val DURATION_UPDATE_STEP_MS = 1_000L
    }
}

fun normalizePartyCode(input: String): String =
    input.uppercase().filter { it in PARTY_CODE_ALPHABET }

fun isValidPartyCode(input: String): Boolean = normalizePartyCode(input).length == PARTY_CODE_LENGTH

fun formatPartyCode(code: String): String =
    normalizePartyCode(code).let { if (it.length == PARTY_CODE_LENGTH) "${it.take(4)} ${it.drop(4)}" else it }

const val PARTY_CODE_LENGTH = 8
const val PARTY_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

private fun recentRooms(text: String): List<Pair<String, String>> = text.lineSequence()
    .mapNotNull { line -> line.split('\t').takeIf { it.size == 2 && it[0].length == PARTY_CODE_LENGTH }?.let { it[0] to it[1] } }
    .toList()
