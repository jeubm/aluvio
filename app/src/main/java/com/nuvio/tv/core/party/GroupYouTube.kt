package com.nuvio.tv.core.party

import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.Player
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** YouTube in rooms: the TV's part of the mobile GroupYouTube. */
internal object GroupYouTube {
    /** A video the YouTube page has to open (the room's). */
    val openVideo = mutableStateOf<String?>(null)

    // One for every video: what a closing player still has to send outlives it.
    private val scope = CoroutineScope(Dispatchers.Main)

    private fun sharedVideo(): String? =
        SalaSession.state.value.room?.playback?.media?.takeIf { it.kind == "youtube" }?.videoId

    private fun isHost(): Boolean = SalaSession.state.value.let { it.room != null && it.room.hostId == it.memberId }

    /** While the room is on this video nobody moves on by themselves. */
    fun leadsQueue(videoId: String): Boolean = sharedVideo() == videoId

    /** The host's seek reaches everyone, so nobody else skips sponsors on their own. */
    fun mayAutoSkip(videoId: String): Boolean = sharedVideo() != videoId || (isHost() && skipSponsorsForRoom)

    /** The host's choice: skip sponsors for everyone. Saved with the room preferences. */
    @Volatile var skipSponsorsForRoom = true

    /** Keeps [player] in step with the room while the room is on this video. Returns how to stop. */
    fun attach(videoId: String, player: Player): () -> Unit {
        val follower = YouTubeFollower(videoId, player)
        follower.start()
        return follower::stop
    }

    private class YouTubeFollower(private val videoId: String, private val player: Player) : Player.Listener {
        private var ticking: kotlinx.coroutines.Job? = null
        private var appliedRevision = -1L
        private var following = false
        private var nudging = false
        private var reported: String? = null
        private var endedSent = false
        /** Our own change is on its way: the room's old position must not pull the player back. */
        private var sentRevision = -1L
        private var sentAtMs = 0L
        /** Set while we move the player ourselves, so it is not sent back as the user's doing. */
        private var applying = false

        private val playback: SalaPlayback?
            get() = SalaSession.state.value.room?.playback?.takeIf { it.media?.videoId == videoId }

        fun start() {
            player.addListener(this)
            val room = SalaSession.state.value.room
            val media = room?.playback?.media
            // The host's choice goes to the room when it is empty or already on YouTube.
            if (room != null && isHost() && (media == null || (media.kind == "youtube" && media.videoId != videoId))) {
                scope.launch { SalaSession.load(SalaMedia(kind = "youtube", videoId = videoId), playing = true) }
            }
            ticking = scope.launch {
                while (isActive) {
                    tick()
                    delay(500)
                }
            }
        }

        fun stop() {
            ticking?.cancel()
            player.removeListener(this)
            if (nudging) player.setPlaybackSpeed(playback?.rate ?: 1f)
            if (following) scope.launch { SalaSession.setStatus("browsing", behindMs = null, contentKey = null) }
            following = false
        }

        private fun tick() {
            val shared = playback
            if (shared == null) {
                // The room moved to another video while this one was open: follow it.
                if (following) sharedVideo()?.let { openVideo.value = it }
                following = false
                appliedRevision = -1L
                return
            }
            following = true
            val status = if (player.playbackState == Player.STATE_BUFFERING) "buffering" else "ready"
            if (status != reported) {
                reported = status
                scope.launch { SalaSession.setStatus(status, behindMs = null, contentKey = "yt:$videoId") }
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
            if (shared.revision == sentRevision && SalaSession.nowMs() - sentAtMs < 2_000) return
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
            val room = SalaSession.state.value.room ?: return
            if (applying || appliedRevision < 0 || (!isHost() && room.controlMode == "host")) return
            val position = if (player.isCurrentMediaItemLive) 0L else player.currentPosition
            val playing = player.playWhenReady
            val rate = if (nudging) shared.rate else player.playbackParameters.speed
            sentRevision = shared.revision
            sentAtMs = SalaSession.nowMs()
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
            if (playbackState != Player.STATE_ENDED || endedSent || playback == null || !isHost()) return
            endedSent = true
            scope.launch { SalaSession.ended() }
        }
    }
}
