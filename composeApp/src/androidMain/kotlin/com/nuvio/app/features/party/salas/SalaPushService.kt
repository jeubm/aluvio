package com.nuvio.app.features.party.salas

import android.os.Handler
import android.os.Looper
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Data-only messages from the rooms server; the app's start-up has already set the alerts up. */
class SalaPushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        // Reported to the server on the next beat.
        SalaFriends.pushToken = token
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        Handler(Looper.getMainLooper()).post {
            SalaAlerts.push?.invoke(
                data["type"].orEmpty(),
                data["title"].orEmpty(),
                data["body"].orEmpty(),
                data["code"].orEmpty(),
            )
        }
    }
}
