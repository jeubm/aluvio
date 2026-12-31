package com.nuvio.app.features.party

import com.nuvio.app.features.party.salas.SalaChatMessage
import com.nuvio.app.features.party.salas.SalaSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Nuvio's party chat calls, answered by the Aluvio rooms server. The chat keeps numeric ids,
 * so each server id gets the next number as it is first seen.
 */
internal object PartyApi {
    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    // Only touched on the main thread.
    private val ids = mutableMapOf<String, Long>()
    private val clientIds = mutableMapOf<String, String>()
    private val sending = mutableListOf<Pair<String, String>>()

    fun payload(message: SalaChatMessage): PartyChatPayload {
        val state = SalaSession.state.value
        // The server echoes a message before it answers the send, so the echo is matched by its text.
        if (message.memberId == state.memberId && message.id !in clientIds) {
            val pending = sending.indexOfFirst { it.first == message.text }
            if (pending >= 0) clientIds[message.id] = sending.removeAt(pending).second
        }
        val member = state.room?.members?.firstOrNull { it.id == message.memberId }
        return PartyChatPayload(
            id = ids.getOrPut(message.id) { ids.size + 1L },
            memberId = message.memberId,
            name = message.memberName,
            avatarUrl = member?.avatar?.takeIf { it.startsWith("https://") },
            body = message.text,
            clientId = clientIds[message.id],
            sentAt = message.sentAtMs,
            mine = message.memberId == state.memberId,
        )
    }

    suspend fun sendMessage(partyId: String, deviceId: String, body: String, clientId: String): PartyChatSendResult =
        withContext(Dispatchers.Main) {
            val entry = body.trim() to clientId
            sending += entry
            val sent = SalaSession.sendChatMessage(body, clientId)
            sending -= entry
            if (sent == null) return@withContext PartyChatSendResult(error = "network")
            clientIds[sent.id] = clientId
            PartyChatSendResult(message = payload(sent))
        }

    suspend fun listMessages(partyId: String, deviceId: String, after: Long?): PartyChatHistory =
        withContext(Dispatchers.Main) {
            PartyChatHistory(
                messages = SalaSession.state.value.chat.map(::payload).filter { after == null || it.id > after },
            )
        }
}
