package com.aluvio.salas

import kotlinx.serialization.Serializable

@Serializable
data class SalaFriend(val id: String, val name: String, val online: Boolean = false, val inRoom: Boolean = false)

@Serializable
data class SalaPerson(val id: String, val name: String)

@Serializable
data class SalaInvite(val from: String, val code: String)

/** A room open on another device signed in to this account. */
@Serializable
data class SalaOwnRoom(val code: String, val title: String? = null, val hostName: String? = null, val watching: String? = null, val memberCount: Int = 0)

@Serializable
data class SalaSocialAnswer(
    val friends: List<SalaFriend>? = null,
    val requests: List<SalaPerson> = emptyList(),
    val invites: List<SalaInvite> = emptyList(),
    val rooms: List<SalaOwnRoom> = emptyList(),
)

data class SalaSocialState(
    val friends: List<SalaFriend> = emptyList(),
    val requests: List<SalaPerson> = emptyList(),
    /** An invitation received while the app was open, not answered yet. */
    val invite: SalaInvite? = null,
    val rooms: List<SalaOwnRoom> = emptyList(),
)

/** What links the devices of one account and profile. Both apps hash it; it is never sent in clear. */
fun accountLinkSource(userId: String, profileId: Any): String = "aluvio:$userId:$profileId"
