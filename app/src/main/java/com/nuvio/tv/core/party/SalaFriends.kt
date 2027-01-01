package com.nuvio.tv.core.party

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

typealias SalaFriend = com.aluvio.salas.SalaFriend
typealias SalaPerson = com.aluvio.salas.SalaPerson
typealias SalaInvite = com.aluvio.salas.SalaInvite
typealias SalaOwnRoom = com.aluvio.salas.SalaOwnRoom
typealias SalaSocialState = com.aluvio.salas.SalaSocialState
internal typealias SalaSocialAnswer = com.aluvio.salas.SalaSocialAnswer

/** Friends over the rooms server's HTTP route, as the phone does. */
internal object SalaFriends {
    private val client = OkHttpClient()
    private val _state = MutableStateFlow(SalaSocialState())
    val state = _state.asStateFlow()

    fun dismissInvite() = _state.update { it.copy(invite = null) }

    /** False when offline or refused. */
    suspend fun call(clientId: String, action: String, fields: JsonObjectBuilder.() -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            val body = buildJsonObject {
                put("action", action)
                fields()
            }.toString()
            val request = Request.Builder()
                .url("$SALAS_URL/social")
                .header("Authorization", "Bearer $clientId")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext false
                    val answer = SalaJson.decodeFromString(SalaSocialAnswer.serializer(), response.body?.string().orEmpty())
                    _state.update { current ->
                        // Answers without a friend list, such as an invitation sent, leave it as it was.
                        if (answer.friends == null) current
                        else current.copy(
                            friends = answer.friends,
                            requests = answer.requests,
                            invite = answer.invites.lastOrNull() ?: current.invite,
                            rooms = answer.rooms,
                        )
                    }
                    true
                }
            } catch (_: IOException) {
                false
            } catch (_: IllegalArgumentException) {
                false
            }
        }
}
