package com.nuvio.app.features.media

import kotlinx.coroutines.MainScope
import com.nuvio.app.features.player.AluvioPlayback
import com.nuvio.app.features.party.salas.SalaActions
import androidx.media3.common.Player
import com.nuvio.app.features.party.PartyCorrection
import com.nuvio.app.features.party.PartySync
import com.nuvio.app.features.party.PartyPlayback
import com.nuvio.app.features.party.salas.SalaPlayback
import com.nuvio.app.features.party.salas.SalaSession
import com.nuvio.mobilemedia.GroupWatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Keeps the YouTube player in step with the room, when the room is on the same video. */
internal fun installGroupYouTube() {
    MediaPages.openVideo = { GroupWatch.open.value = it }
    GroupWatch.share = SalaActions::shareVideo
    MainScope().launch {
        SalaSession.state.collect {
            GroupWatch.inRoom.value = it.room != null
            GroupWatch.roomVideo.value = it.room?.playback?.media?.videoId
        }
    }
    GroupWatch.mayAutoSkip = { videoId ->
        // The host's seek reaches everyone, so nobody else skips on their own.
        val state = SalaSession.state.value
        state.room?.playback?.media?.videoId != videoId ||
            (state.isHost && AluvioPlayback.state.value.roomSkipSponsors)
    }
    GroupWatch.leadsQueue = { videoId ->
        // While the room is on this video nobody moves on by themselves.
        SalaSession.state.value.room?.playback?.media?.videoId == videoId
    }
    GroupWatch.attach = { videoId, player ->
        val follower = YouTubeFollower(videoId, player)
        follower.start()
        follower::stop
    }
}

private class YouTubeFollower(private val videoId: String, private val player: Player) : Player.Listener {
    private val scope = CoroutineScope(Dispatchers.Main)
    private var job: Job? = null
    private var appliedRevision = -1L
    private var following = false
    private var nudging = false
    private var reported: String? = null
    private var endedSent = false
    /** Set while we move the player ourselves, so it is not sent back as the user's doing. */
    private var applying = false

    private val room get() = SalaSession.state.value.room
    private val playback: SalaPlayback? get() = room?.playback?.takeIf { it.media?.videoId == videoId }

    fun start() {
        player.addListener(this)
        job = scope.launch {
            while (isActive) {
                tick()
                delay(500)
            }
        }
    }

    fun stop() {
        job?.cancel()
        player.removeListener(this)
        if (nudging) player.setPlaybackSpeed(playback?.rate ?: 1f)
        if (following) scope.launch { SalaSession.setStatus("browsing") }
        // The room moved to another video while this one was open: follow it.
        following = false
    }

    private fun tick() {
        val shared = playback
        if (shared == null) {
            val next = room?.playback?.media?.videoId
            if (following && next != null) GroupWatch.open.value = next
            following = false
            appliedRevision = -1L
            return
        }
        following = true
        val status = if (player.playbackState == Player.STATE_BUFFERING) "buffering" else "ready"
        if (status != reported) {
            reported = status
            scope.launch { SalaSession.setStatus(status, contentKey = "yt:$videoId") }
        }
        if (player.playbackState != Player.STATE_READY) return
        // A live stream has no shared position: everyone stays at its edge and only play and pause travel.
        if (player.isCurrentMediaItemLive) {
            if (shared.revision != appliedRevision) {
                appliedRevision = shared.revision
                apply {
                    if (shared.playing && !player.playWhenReady) player.seekToDefaultPosition()
                    player.playWhenReady = shared.playing
                }
            } else if (!shared.playing && player.playWhenReady) {
                apply { player.playWhenReady = false }
            }
            return
        }
        val duration = player.duration.coerceAtLeast(0L)
        val state = PartyPlayback(shared.revision, shared.by, !shared.playing, shared.positionMs, shared.rate, shared.anchorServerMs)
        val expected = PartySync.expectedPositionMs(state, SalaSession.nowMs(), duration)
        if (shared.revision != appliedRevision) {
            appliedRevision = shared.revision
            apply {
                if (abs(player.currentPosition - expected) > PartySync.PAUSED_TOLERANCE_MS) player.seekTo(expected)
                if (abs(player.playbackParameters.speed - shared.rate) > 0.01f) player.setPlaybackSpeed(shared.rate)
                player.playWhenReady = shared.playing
            }
            return
        }
        // A guest who paused on their own stays paused; playing again catches up.
        if (!player.playWhenReady) return
        if (!shared.playing) {
            apply { player.playWhenReady = false }
            return
        }
        when (val correction = PartySync.correction(player.currentPosition, expected, state, nudging)) {
            is PartyCorrection.Seek -> apply { player.seekTo(correction.positionMs) }
            is PartyCorrection.Nudge -> {
                nudging = true
                apply { player.setPlaybackSpeed(correction.rate) }
            }
            PartyCorrection.InSync -> if (nudging) {
                nudging = false
                apply { player.setPlaybackSpeed(shared.rate) }
            }
        }
    }

    private inline fun apply(change: () -> Unit) {
        applying = true
        change()
        applying = false
    }

    private fun publish() {
        val shared = playback ?: return
        if (applying || appliedRevision < 0 || !SalaSession.state.value.canControl) return
        val position = if (player.isCurrentMediaItemLive) 0L else player.currentPosition
        val playing = player.playWhenReady
        val rate = if (nudging) shared.rate else player.playbackParameters.speed
        scope.launch { SalaSession.sync(position, playing, rate, waiting = false, atMs = SalaSession.nowMs()) }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) publish()
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK) publish()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        // Watching it again must be able to move the room on again.
        if (playbackState != Player.STATE_ENDED) endedSent = false
        if (playbackState != Player.STATE_ENDED || endedSent || playback == null || !SalaSession.state.value.isHost) return
        endedSent = true
        scope.launch { SalaSession.ended() }
    }
}
