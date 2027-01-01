package com.nuvio.app.features.party.salas

import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.sync.SyncClientIdentity
import com.nuvio.app.features.addons.httpPostJsonWithHeaders
import com.nuvio.app.features.profiles.ProfilePinCrypto
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

typealias SalaFriend = com.aluvio.salas.SalaFriend
typealias SalaPerson = com.aluvio.salas.SalaPerson
typealias SalaInvite = com.aluvio.salas.SalaInvite
typealias SalaOwnRoom = com.aluvio.salas.SalaOwnRoom
typealias SalaSocialState = com.aluvio.salas.SalaSocialState
internal typealias SalaSocialAnswer = com.aluvio.salas.SalaSocialAnswer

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
        accountLink()?.let { put("account", it) }
    }

    /** Same on the phone and the TV: one account and profile, never sent in clear. */
    private fun accountLink(): String? {
        val account = AuthRepository.state.value as? AuthState.Authenticated ?: return null
        if (account.isAnonymous) return null
        return ProfilePinCrypto.sha256Hex(com.aluvio.salas.accountLinkSource(account.userId, ProfileRepository.activeProfileId)).lowercase()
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
                rooms = answer.rooms,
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
