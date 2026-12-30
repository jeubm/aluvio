package com.nuvio.app.features.party.salas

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
import com.nuvio.app.R

private const val CHANNEL = "salas_chat"
private const val NOTIFICATION = 7_301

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
    SalaAlerts.message = post@{ author, text, inviteCode ->
        if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@post
        val notifications = NotificationManagerCompat.from(app)
        if (!notifications.areNotificationsEnabled()) return@post
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notifications.createNotificationChannel(
                NotificationChannel(CHANNEL, "Ver en grupo", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val open = Intent(Intent.ACTION_VIEW, Uri.parse("aluvio://join/$inviteCode")).setPackage(app.packageName)
        val notification = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_small)
            .setContentTitle(author)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(app, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            .build()
        // The permission may have been withdrawn between the check and the call.
        runCatching { notifications.notify(NOTIFICATION, notification) }
    }
}
