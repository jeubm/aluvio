package com.nuvio.tv.core.party

import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONObject

private const val ACK_TIMEOUT_MS = 10_000L

private val SALA_EVENTS = listOf("room:snapshot", "room:ended", "room:removed", "stream:shared", "chat:message", "chat:reaction", "control:asked", "link:asked", "playback:requested", "playback:answered", "roulette:result", "voice:signal")

internal class SalaSocket(
    url: String,
    onEvent: (String, JsonObject) -> Unit,
    onConnected: (Boolean) -> Unit,
) {
    private val socket: Socket = IO.socket(url)

    init {
        socket.on(Socket.EVENT_CONNECT) { onConnected(true) }
        socket.on(Socket.EVENT_DISCONNECT) { onConnected(false) }
        SALA_EVENTS.forEach { event ->
            socket.on(event) { args ->
                val payload = args.firstOrNull() as? JSONObject ?: return@on
                onEvent(event, payload.toJsonObject())
            }
        }
    }

    fun connect() {
        socket.connect()
    }

    suspend fun request(event: String, fields: JsonObject): JsonObject {
        // Without this the client queues the request and may send it long after it stopped mattering.
        if (!socket.connected()) throw SalaException("OFFLINE", "Not connected.")
        val payload = JSONObject(JsonObject(fields + ("v" to JsonPrimitive(1))).toString())
        val ack = withTimeoutOrNull(ACK_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                socket.emit(
                    event,
                    arrayOf<Any>(payload),
                    Ack { args ->
                        if (continuation.isActive) continuation.resume(args.firstOrNull() as? JSONObject)
                    },
                )
            }
        }?.toJsonObject() ?: throw SalaException("TIMEOUT", "No answer from the server.")
        if (ack["ok"]?.jsonPrimitive?.boolean != true) {
            val error = ack["error"]?.jsonObject
            throw SalaException(
                error?.get("code")?.jsonPrimitive?.content ?: "INTERNAL",
                error?.get("message")?.jsonPrimitive?.content ?: "Request failed.",
            )
        }
        return ack
    }

    fun close() {
        socket.off()
        socket.disconnect()
    }

    private fun JSONObject.toJsonObject(): JsonObject = SalaJson.parseToJsonElement(toString()).jsonObject
}
