package com.nuvio.app.features.party.salas

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.nuvio.app.R

private const val CHANNEL = "salas_voice"
private const val NOTIFICATION = 8_403

/** Keeps the microphone working while the call goes on with the app in the background. */
class SalaVoiceService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Without it the call still works on screen, so a refusal is not worth a crash.
        runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION,
                notification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0,
            )
        }.onFailure { stopSelf() }
        return START_NOT_STICKY
    }

    // Swiping the app away hangs up.
    override fun onTaskRemoved(rootIntent: Intent?) {
        SalaVoice.leave()
        stopSelf()
    }

    private fun notification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Llamada de la sala", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val open = packageManager.getLaunchIntentForPackage(packageName)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_small)
            .setContentTitle("Llamada de la sala en curso")
            .setOngoing(true)
            .setContentIntent(open?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) })
            .build()
    }

    companion object {
        /** Joining the call happens on screen, which is when Android lets a microphone service start. */
        fun start(context: Context) {
            runCatching { context.startService(Intent(context, SalaVoiceService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SalaVoiceService::class.java))
        }
    }
}
