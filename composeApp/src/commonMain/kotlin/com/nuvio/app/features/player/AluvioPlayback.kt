package com.nuvio.app.features.player

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.player_ends_at
import org.jetbrains.compose.resources.stringResource

enum class VoiceBoost(val db: Float) { OFF(0f), SOFT(4f), STRONG(8f) }

data class AluvioPlaybackState(
    val voiceBoost: VoiceBoost = VoiceBoost.OFF,
    val seekSeconds: Int = 10,
    val showEndTime: Boolean = true,
    /** As host, skip sponsors for the whole room. */
    val roomSkipSponsors: Boolean = true,
    val notifyMessages: Boolean = true,
    val notifyActivity: Boolean = true,
    /** As host, share the link with the room without being asked. Off: a link can carry private keys. */
    val shareLink: Boolean = false,
)

/**
 * Aluvio's own playback options, kept apart from Nuvio's settings so its files barely change.
 * Saved on this device only; mobile-media reads the same preferences.
 */
object AluvioPlayback {
    val seekChoices = listOf(5, 10, 30)

    /** The platform sets these at start-up. */
    var write: (key: String, value: String) -> Unit = { _, _ -> }

    /** The time of day [ms] from now, in the phone's 12 or 24 hour format. */
    var clockIn: (ms: Long) -> String = { "" }

    private val _state = MutableStateFlow(AluvioPlaybackState())
    val state = _state.asStateFlow()

    val seekStepMs: Long get() = _state.value.seekSeconds * 1_000L

    fun load(read: (key: String) -> String?) {
        _state.value = AluvioPlaybackState(
            voiceBoost = VoiceBoost.entries.firstOrNull { it.name == read("voice_boost") } ?: VoiceBoost.OFF,
            seekSeconds = read("seek_seconds")?.toIntOrNull()?.takeIf { it in seekChoices } ?: 10,
            showEndTime = read("end_time") != "false",
            roomSkipSponsors = read("room_sponsors") != "false",
            notifyMessages = read("notify_messages") != "false",
            notifyActivity = read("notify_activity") != "false",
            shareLink = read("share_link") == "true",
        )
    }

    fun setVoiceBoost(value: VoiceBoost) {
        _state.update { it.copy(voiceBoost = value) }
        write("voice_boost", value.name)
    }

    fun setSeekSeconds(value: Int) {
        _state.update { it.copy(seekSeconds = value) }
        write("seek_seconds", value.toString())
    }

    fun setShowEndTime(value: Boolean) {
        _state.update { it.copy(showEndTime = value) }
        write("end_time", value.toString())
    }

    fun setRoomSkipSponsors(value: Boolean) {
        _state.update { it.copy(roomSkipSponsors = value) }
        write("room_sponsors", value.toString())
    }

    fun setNotifyMessages(value: Boolean) {
        _state.update { it.copy(notifyMessages = value) }
        write("notify_messages", value.toString())
    }

    fun setNotifyActivity(value: Boolean) {
        _state.update { it.copy(notifyActivity = value) }
        write("notify_activity", value.toString())
    }

    fun setShareLink(value: Boolean) {
        _state.update { it.copy(shareLink = value) }
        write("share_link", value.toString())
    }
}

internal fun seekBackIcon(seconds: Int) = when (seconds) {
    5 -> Icons.Rounded.Replay5
    30 -> Icons.Rounded.Replay30
    else -> Icons.Rounded.Replay10
}

internal fun seekForwardIcon(seconds: Int) = when (seconds) {
    5 -> Icons.Rounded.Forward5
    30 -> Icons.Rounded.Forward30
    else -> Icons.Rounded.Forward10
}

/** " · ends 23:14", or nothing when it is off or the length is unknown. */
@Composable
internal fun endsAtSuffix(positionMs: Long, durationMs: Long, speed: Float): String {
    val options by AluvioPlayback.state.collectAsStateWithLifecycle()
    if (!options.showEndTime || durationMs <= 0L) return ""
    val remainingMs = ((durationMs - positionMs).coerceAtLeast(0L) / speed.coerceAtLeast(0.1f)).toLong()
    return " · " + stringResource(Res.string.player_ends_at, AluvioPlayback.clockIn(remainingMs))
}
