package com.nuvio.app.core.diagnostics

import android.text.format.DateFormat
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import com.nuvio.app.features.party.salas.RecentSalas
import com.nuvio.app.features.regalo.Regalo
import com.nuvio.app.features.player.AluvioPlayback
import com.nuvio.app.features.party.salas.SalaDiary
import com.nuvio.app.core.ui.glass.GlassBarSurface
import com.nuvio.app.features.party.salas.SalaGlass
import com.nuvio.app.features.party.salas.SalaQr
import com.nuvio.app.features.party.salas.SalaSession
import com.nuvio.app.features.party.salas.SalaThemes
import com.nuvio.app.features.party.salas.installSalaVoice
import com.nuvio.app.features.party.salas.installSalaAlerts
import java.io.File
import java.util.Date

internal fun installCrashLog(context: Context) {
    val file = File(context.filesDir, "last_crash.txt")
    fun header() = "Aluvio " + context.packageManager.getPackageInfo(context.packageName, 0).versionName +
        " · Android ${Build.VERSION.RELEASE} · ${Build.MODEL} · ${Date()}"

    CrashReport.share = {
        // The app's own recent log explains failures that don't close it (a video, a page).
        val recent = runCatching {
            ProcessBuilder("logcat", "-d", "-v", "time", "-t", "600", "--pid=${Process.myPid()}")
                .start().inputStream.bufferedReader().use { it.readText() }
        }.getOrDefault("")
        val crash = if (file.exists()) file.readText() else "Sin cierres inesperados."
        val text = header() + "\n\n" + crash + "\n\n--- Registro reciente ---\n" +
            CrashReport.redact(recent).takeLast(60_000)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    val salas = context.getSharedPreferences("aluvio_salas", Context.MODE_PRIVATE)
    SalaQr.encode = { text ->
        val code = Encoder.encode(text, ErrorCorrectionLevel.M).matrix
        List(code.height) { y -> BooleanArray(code.width) { x -> code.get(x, y).toInt() == 1 } }
    }
    installSalaVoice(context)
    installSalaAlerts(context)
    SalaGlass.surface = { hazeState, modifier -> GlassBarSurface(hazeState, modifier) }
    val regalo = context.getSharedPreferences("aluvio_regalo", Context.MODE_PRIVATE)
    // The assets only exist in a gift build (-Paluvio.regalo), so anywhere else this finds nothing.
    Regalo.load = {
        if (regalo.getBoolean("seen", false)) null else runCatching {
            val text = context.assets.open("regalo/texto.txt").bufferedReader().use { it.readText() }
            Regalo.parse(text, "file:///android_asset/regalo/foto.jpg")
        }.getOrNull()
    }
    Regalo.markSeen = { regalo.edit().putBoolean("seen", true).apply() }
    RecentSalas.read = { salas.getString("recent", "").orEmpty() }
    RecentSalas.write = { salas.edit().putString("recent", it).apply() }
    SalaSession.readResume = { salas.getString("resume", "").orEmpty() }
    SalaSession.writeResume = { salas.edit().putString("resume", it).apply() }
    val playback = context.getSharedPreferences("aluvio_player", Context.MODE_PRIVATE)
    AluvioPlayback.load { playback.getString(it, null) }
    AluvioPlayback.write = { key, value -> playback.edit().putString(key, value).apply() }
    AluvioPlayback.clockIn = { DateFormat.getTimeFormat(context).format(Date(System.currentTimeMillis() + it)) }
    SalaDiary.read = { salas.getString("diary", "").orEmpty() }
    SalaDiary.write = { salas.edit().putString("diary", it).apply() }
    SalaThemes.read = { salas.getString("themes", "").orEmpty() }
    SalaThemes.write = { salas.edit().putString("themes", it).apply() }
    TextShare.share = { shared ->
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shared)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        runCatching {
            file.writeText(header() + "\n" + CrashReport.redact(error.stackTraceToString().take(20_000)))
        }
        previous?.uncaughtException(thread, error)
    }
}
