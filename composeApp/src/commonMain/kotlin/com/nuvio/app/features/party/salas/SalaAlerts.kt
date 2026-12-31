package com.nuvio.app.features.party.salas

import androidx.compose.runtime.Composable

/**
 * Chat notifications while the app is in the background and still connected. The platform decides
 * whether it is in the background; reaching a closed app would need push messaging.
 */
object SalaAlerts {
    /** The room or its player is in front, so it shows the news itself. */
    var roomOnScreen = false

    /** Asks for the notification permission where the phone needs it; set by the platform. */
    var askPermission: (@Composable () -> Unit)? = null

    var message: ((author: String, text: String, inviteCode: String) -> Unit)? = null

    /** Someone joined, reacted or asks for control. */
    var activity: ((text: String, inviteCode: String) -> Unit)? = null
    /** A push message, received with the app closed or out of the room. */
    var push: ((type: String, title: String, text: String, inviteCode: String) -> Unit)? = null
}
