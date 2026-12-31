package com.nuvio.app.features.party.salas

import com.nuvio.app.core.sync.SyncClientIdentity
import com.nuvio.app.features.addons.httpPostJsonWithHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class SalaFriend(val id: String, val name: String, val online: Boolean = false, val inRoom: Boolean = false)

@Serializable
data class SalaPerson(val id: String, val name: String)

@Serializable
data class SalaInvite(val from: String, val code: String)

@Serializable
private data class SalaSocialAnswer(
    val friends: List<SalaFriend>? = null,
    val requests: List<SalaPerson> = emptyList(),
    val invites: List<SalaInvite> = emptyList(),
)

data class SalaSocialState(
    val friends: List<SalaFriend> = emptyList(),
    val requests: List<SalaPerson> = emptyList(),
    /** An invitation received while the app was open, not answered yet. */
    val invite: SalaInvite? = null,
)

/** Friends and who is connected. Online means the app is open: it reports once a minute. */
object SalaFriends {
    private val _state = MutableStateFlow(SalaSocialState())
    val state = _state.asStateFlow()

    /** Set by the platform when it has push messaging. */
    var pushToken: String? = null

    suspend fun refresh() = call("hello") {
        put("name", salaUserName())
        pushToken?.let { put("pushToken", it) }
        put("inRoom", SalaSession.state.value.room != null)
    }

    suspend fun answer(id: String, accept: Boolean) = call("answer") {
        put("id", id)
        put("accept", accept)
    }

    suspend fun remove(id: String) = call("remove") { put("id", id) }

    suspend fun invite(id: String, inviteCode: String) = call("invite") {
        put("id", id)
        put("inviteCode", inviteCode)
    }

    fun dismissInvite() = _state.update { it.copy(invite = null) }

    private suspend fun call(action: String, fields: JsonObjectBuilder.() -> Unit): Boolean = try {
        val body = buildJsonObject {
            put("action", action)
            fields()
        }
        val answer = SalaJson.decodeFromString<SalaSocialAnswer>(
            httpPostJsonWithHeaders(
                "$SALAS_URL/social",
                body.toString(),
                mapOf("Authorization" to "Bearer ${SyncClientIdentity.currentClientId()}"),
            ),
        )
        _state.update { current ->
            // Answers without a friend list, such as an invitation sent, leave it as it was.
            if (answer.friends == null) current
            else current.copy(
                friends = answer.friends,
                requests = answer.requests,
                invite = answer.invites.lastOrNull() ?: current.invite,
            )
        }
        true
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        // Offline or an older server; the next beat tries again.
        false
    }
}
