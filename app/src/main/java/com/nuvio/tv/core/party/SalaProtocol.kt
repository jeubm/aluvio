package com.nuvio.tv.core.party

// Rooms protocol, shared with the other app: compartido/src (repository root).

internal val SalaJson = com.aluvio.salas.SalaJson

typealias SalaMedia = com.aluvio.salas.SalaMedia
typealias SalaMeta = com.aluvio.salas.SalaMeta
typealias SalaSource = com.aluvio.salas.SalaSource
typealias SalaPlayback = com.aluvio.salas.SalaPlayback
typealias SalaMember = com.aluvio.salas.SalaMember
typealias SalaQueueItem = com.aluvio.salas.SalaQueueItem
typealias SalaVotes = com.aluvio.salas.SalaVotes
typealias SalaSnapshot = com.aluvio.salas.SalaSnapshot
typealias SalaChatReply = com.aluvio.salas.SalaChatReply
typealias SalaChatMessage = com.aluvio.salas.SalaChatMessage
typealias SalaPlaybackRequest = com.aluvio.salas.SalaPlaybackRequest
typealias SalaRequestedCommand = com.aluvio.salas.SalaRequestedCommand
typealias SalaException = com.aluvio.salas.SalaException

/** What guests are waiting on the host for. */
data class SalaAsks(
    /** Member id to name. */
    val control: Map<String, String> = emptyMap(),
    /** Name of a guest who asked for the link. */
    val link: String? = null,
    val playback: List<SalaPlaybackRequest> = emptyList(),
)
