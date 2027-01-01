package com.nuvio.app.features.party.salas

import kotlinx.serialization.json.JsonObject

/** Connection to the rooms server. Reconnects on its own; the caller resumes its room on each connect. */
internal expect class SalaSocket(
    url: String,
    onEvent: (String, JsonObject) -> Unit,
    onConnected: (Boolean) -> Unit,
) {
    fun connect()

    /** Sends one protocol request and returns its ack, or throws [SalaException]. */
    suspend fun request(event: String, fields: JsonObject): JsonObject

    fun close()
}

internal val SALA_EVENTS = listOf(
    "voice:signal",
    "room:snapshot",
    "roulette:result",
    "room:ended",
    "room:removed",
    "stream:shared",
    "chat:message",
    "chat:typing",
    "chat:cleared",
    "chat:reaction",
    "playback:requested",
    "playback:answered",
    "control:asked",
    "link:asked",
)
