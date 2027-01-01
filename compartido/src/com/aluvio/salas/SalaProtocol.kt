package com.aluvio.salas

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Wire models of the Aluvio rooms server (salas/README.md, protocol v1).

val SalaJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

/** kind is "movie", "episode" or "youtube"; the server rejects fields that do not belong to it. */
@Serializable
data class SalaMedia(
    val kind: String,
    val providerId: String? = null,
    val contentId: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val editionId: String? = null,
    val videoId: String? = null,
)

/** How to show what is playing, and which file the host picked. Never a video URL. */
@Serializable
data class SalaMeta(
    val title: String? = null,
    val episodeTitle: String? = null,
    val poster: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val description: String? = null,
    val source: SalaSource? = null,
)

@Serializable
data class SalaSource(
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val filename: String? = null,
    val videoSize: Long? = null,
    val bingeGroup: String? = null,
    val name: String? = null,
)

@Serializable
data class SalaPlayback(
    val media: SalaMedia? = null,
    val durationMs: Long? = null,
    val positionMs: Long = 0,
    val anchorServerMs: Long = 0,
    val rate: Float = 1f,
    val playing: Boolean = false,
    val revision: Long = 0,
    val meta: SalaMeta? = null,
    /** Member who made the last change, null when the server moved on by itself. */
    val by: String? = null,
    val waiting: Boolean = false,
) {
    /** Where playback should be at [serverNowMs]; same formula as the server. */
    fun positionAt(serverNowMs: Long): Long {
        if (!playing) return positionMs
        val projected = positionMs + ((serverNowMs - anchorServerMs).coerceAtLeast(0) * rate).toLong()
        return projected.coerceAtMost(durationMs ?: 604_800_000L)
    }
}

@Serializable
data class SalaMember(
    val id: String,
    val name: String,
    val connected: Boolean = true,
    val status: String = "browsing",
    val behindMs: Long? = null,
    val contentKey: String? = null,
    /** In the voice chat, and whether their microphone is off. */
    val voice: Boolean = false,
    val muted: Boolean = false,
    val avatar: String? = null,
    val role: String = "guest",
    /** The same for every device of one account. */
    val person: String? = null,
)

/**
 * One row per person: this device's entry if it is theirs, else the host's or the first one. It carries the
 * highest role, and what the device that is watching is doing.
 */
fun List<SalaMember>.onePerPerson(selfId: String?): List<SalaMember> = groupBy { it.person ?: it.id }.values.map { devices ->
    val shown = devices.firstOrNull { it.id == selfId } ?: devices.firstOrNull { it.role == "host" } ?: devices.first()
    val watching = devices.firstOrNull { it.connected && it.status != "browsing" } ?: shown
    shown.copy(
        role = listOf("host", "cohost").firstOrNull { role -> devices.any { it.role == role } } ?: shown.role,
        connected = devices.any { it.connected },
        avatar = shown.avatar ?: devices.firstNotNullOfOrNull { it.avatar },
        status = watching.status,
        behindMs = watching.behindMs,
        contentKey = watching.contentKey,
    )
}

@Serializable
data class SalaQueueItem(
    val id: String,
    val media: SalaMedia,
    val durationMs: Long? = null,
    val title: String? = null,
    val addedBy: String? = null,
    val meta: SalaMeta? = null,
    val votes: SalaVotes = SalaVotes(),
)

@Serializable
data class SalaVotes(val up: Int = 0, val down: Int = 0)

@Serializable
data class SalaSnapshot(
    val roomId: String,
    val inviteCode: String,
    val hostId: String,
    val controlMode: String = "host",
    val topic: String? = null,
    val version: Long = 0,
    val serverTimeMs: Long = 0,
    val members: List<SalaMember> = emptyList(),
    val playback: SalaPlayback = SalaPlayback(),
    val queue: List<SalaQueueItem> = emptyList(),
    val title: String? = null,
    val locked: Boolean = false,
    val sortByVotes: Boolean = false,
    val loop: Boolean = false,
    val autoNext: Boolean = false,
    /** Fixed room: the server keeps it, and its code, for months. */
    val pinned: Boolean = false,
)

@Serializable
data class SalaChatReply(val id: String, val memberId: String, val memberName: String, val text: String)

@Serializable
data class SalaChatMessage(
    val id: String,
    val memberId: String,
    val memberName: String,
    val text: String,
    val sentAtMs: Long = 0,
    val replyTo: SalaChatReply? = null,
    /** Emoji to the members who reacted with it. */
    val reactions: Map<String, List<String>> = emptyMap(),
)

@Serializable
data class SalaPlaybackRequest(
    val requestId: String,
    val memberId: String,
    val memberName: String,
    val command: SalaRequestedCommand,
)

@Serializable
data class SalaRequestedCommand(val kind: String, val positionMs: Long? = null)

@Serializable
data class SalaPlaybackAnswer(val requestId: String, val accepted: Boolean)

class SalaException(val code: String, message: String) : Exception(message)
