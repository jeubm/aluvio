package com.nuvio.app.features.party.salas

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random
import com.nuvio.app.features.player.AluvioPlayback
import androidx.core.app.RemoteInput
import android.content.BroadcastReceiver
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.firebase.messaging.FirebaseMessaging
import com.nuvio.app.R

private const val CHANNEL = "salas_chat"
// Music uses 7301 and 7302.
private const val NOTIFICATION = 8_401
private const val ACTIVITY_NOTIFICATION = 8_402
private const val ACTION_REPLY = "com.aluvio.app.SALA_REPLY"
private const val ACTION_MUTE = "com.aluvio.app.SALA_MUTE"
private const val REPLY_TEXT = "reply"

/** In the manifest, so the buttons of a notification still work after Android drops the process. */
class SalaAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notifications = NotificationManagerCompat.from(context)
        if (intent.action == ACTION_MUTE) {
            AluvioPlayback.setNotifyActivity(false)
            notifications.cancel(ACTIVITY_NOTIFICATION)
            return
        }
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REPLY_TEXT)?.toString()?.trim()
        if (text.isNullOrEmpty()) return
        val pending = goAsync()
        MainScope().launch {
            // Android cuts the network seconds after leaving the app and gives it back for this reply: wait for the room.
            val sent = withTimeoutOrNull(25_000) {
                SalaSession.restore()
                SalaSession.state.first { it.connected && it.room != null }
                SalaSession.sendChatMessage(text, "m${Random.nextLong().toULong()}")
            }
            // Android 15 ignores cancel after a direct reply until the notification is posted again without the reply box.
            runCatching {
                notifications.notify(
                    NOTIFICATION,
                    NotificationCompat.Builder(context, CHANNEL)
                        .setSmallIcon(R.drawable.ic_notification_small)
                        .setContentTitle("Ver en grupo")
                        .setContentText(text)
                        .setSilent(true)
                        .build(),
                )
            }
            // Posting is asynchronous: an immediate cancel would still find the old one.
            delay(300)
            notifications.cancel(NOTIFICATION)
            if (sent == null) SalaAlerts.activity?.invoke("No se pudo enviar tu respuesta", "")
            pending.finish()
        }
    }
}

internal fun installSalaAlerts(context: Context) {
    val app = context.applicationContext
    SalaAlerts.askPermission = {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        // Android shows the dialog once; after a refusal this does nothing.
        LaunchedEffect(Unit) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !NotificationManagerCompat.from(app).areNotificationsEnabled()
            ) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    fun action(name: String, mutable: Boolean): PendingIntent = PendingIntent.getBroadcast(
        app,
        0,
        Intent(app, SalaAlertReceiver::class.java).setAction(name),
        // A reply needs a mutable intent so Android can attach the typed text.
        PendingIntent.FLAG_UPDATE_CURRENT or when {
            !mutable -> PendingIntent.FLAG_IMMUTABLE
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> PendingIntent.FLAG_MUTABLE
            else -> 0
        },
    )

    fun post(id: Int, title: String, text: String, inviteCode: String, extra: NotificationCompat.Action?) {
        // With the room on screen it shows the news itself; minimised or in the background nothing else would.
        if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
            SalaAlerts.roomOnScreen && SalaSession.state.value.room != null
        ) return
        val notifications = NotificationManagerCompat.from(app)
        if (!notifications.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notifications.createNotificationChannel(
                NotificationChannel(CHANNEL, "Ver en grupo", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val link = if (inviteCode.isEmpty()) "aluvio://join" else "aluvio://join/$inviteCode"
        val open = Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(app.packageName)
        val notification = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_small)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(app, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            .apply { if (extra != null) addAction(extra) }
            .build()
        // The permission may have been withdrawn between the check and the call.
        runCatching { notifications.notify(id, notification) }
    }

    SalaAlerts.push = { type, title, text, inviteCode ->
        // Out of the room there is no socket, so no reply or mute buttons.
        if (type != "chat" || AluvioPlayback.state.value.notifyMessages) {
            post(if (type == "chat") NOTIFICATION else ACTIVITY_NOTIFICATION, title, text, inviteCode, null)
        }
    }
    // Fails quietly in builds without google-services.json.
    runCatching {
        FirebaseMessaging.getInstance().token.addOnSuccessListener { SalaFriends.pushToken = it }
    }

    SalaAlerts.message = { author, text, inviteCode ->
        if (AluvioPlayback.state.value.notifyMessages) {
            val reply = NotificationCompat.Action.Builder(0, "Responder", action(ACTION_REPLY, mutable = true))
                .addRemoteInput(RemoteInput.Builder(REPLY_TEXT).setLabel("Responder…").build())
                .build()
            post(NOTIFICATION, author, text, inviteCode, reply)
        }
    }
    SalaAlerts.activity = { text, inviteCode ->
        if (AluvioPlayback.state.value.notifyActivity) {
            val mute = NotificationCompat.Action.Builder(0, "Silenciar estos avisos", action(ACTION_MUTE, mutable = false)).build()
            post(ACTIVITY_NOTIFICATION, "Ver en grupo", text, inviteCode, mute)
        }
    }
}
