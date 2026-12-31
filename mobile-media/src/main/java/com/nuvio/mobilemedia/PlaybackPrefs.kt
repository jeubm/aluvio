package com.nuvio.mobilemedia

import android.content.Context
import android.text.format.DateFormat
import java.util.Date

/** Aluvio's playback options, written by the app (AluvioPlayback in composeApp) and only read here. */
internal object PlaybackPrefs {
    private fun prefs(context: Context) = context.getSharedPreferences("aluvio_player", Context.MODE_PRIVATE)

    fun seekSeconds(context: Context): Int = prefs(context).getString("seek_seconds", null)?.toIntOrNull() ?: 10

    /** " · ends 23:14", or nothing when it is off or the length is unknown. */
    fun endsAtSuffix(context: Context, positionMs: Long, durationMs: Long, speed: Float): String {
        if (prefs(context).getString("end_time", null) == "false" || durationMs <= 0L) return ""
        val remainingMs = ((durationMs - positionMs).coerceAtLeast(0L) / speed.coerceAtLeast(0.1f)).toLong()
        val clock = DateFormat.getTimeFormat(context).format(Date(System.currentTimeMillis() + remainingMs))
        return " · " + context.getString(R.string.playback_ends_at, clock)
    }
}
