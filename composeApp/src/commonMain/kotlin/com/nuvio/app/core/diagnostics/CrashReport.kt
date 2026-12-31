package com.nuvio.app.core.diagnostics

/** The last crash, kept on the phone. It only leaves it when the user shares it. */
internal object CrashReport {
    /** Set at start-up when there is a saved crash. */
    var share: (() -> Unit)? = null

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
