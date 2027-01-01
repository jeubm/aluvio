package com.nuvio.tv.core.diagnostics

import android.content.Context
import android.os.Build
import java.io.File
import java.util.Date

/** The last crash, kept on the TV so it can be read there. Same redaction as the phone. */
internal object CrashLog {
    private fun file(context: Context) = File(context.filesDir, "last_crash.txt")

    fun read(context: Context): String? = file(context).takeIf { it.exists() }?.readText()

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val version = app.packageManager.getPackageInfo(app.packageName, 0).versionName
                file(app).writeText(
                    "Aluvio TV $version · Android ${Build.VERSION.RELEASE} · ${Build.MODEL} · ${Date()}\n" +
                        redact(error.stackTraceToString().take(20_000))
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    private val secrets = listOf(
        Regex("""[A-Za-z][A-Za-z0-9+.-]*:(//|\?)[^\s"')\]]*""") to "[url]",
        Regex("""[\w.+-]+@[\w-]+\.[\w.-]+""") to "[email]",
        Regex("""(?i)\bbearer\s+\S+""") to "[secret]",
        Regex("""(?i)\bbasic\s+[A-Za-z0-9+/=]{8,}""") to "[secret]",
        // Also inside longer names and quoted JSON, such as "access_token":"…".
        Regex("""(?i)((?:token|key|password|secret|auth|authorization|cookie)["']?\s*[=:]\s*["']?)[^\s,&;}"']+""") to "$1[secret]",
        // Long mixed runs of letters and digits: keys and signed ids. Class names have no digits.
        Regex("""\b(?=[A-Za-z_-]*\d)(?=[\d_-]*[A-Za-z])[A-Za-z0-9_-]{24,}""") to "[secret]",
        Regex("""\b\d{1,3}(\.\d{1,3}){3}(:\d+)?""") to "[ip]",
    )

    fun redact(text: String): String = secrets.fold(text) { out, (pattern, with) -> pattern.replace(out, with) }
}
