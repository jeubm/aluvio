package com.nuvio.app.features.regalo

/** A private dedication shown once. Its photo and words only exist in a build made for that person. */
data class RegaloContent(val date: String, val title: String, val signature: String, val words: String, val photo: String)

object Regalo {
    /** The platform sets these at start-up; [load] gives null when there is nothing to show. */
    var load: () -> RegaloContent? = { null }
    var markSeen: () -> Unit = {}

    /** Date, title and signature on the first three lines, then the words. */
    internal fun parse(text: String, photo: String): RegaloContent? {
        val lines = text.trim().lines()
        val words = lines.drop(3).joinToString("\n").trim()
        if (words.isEmpty()) return null
        return RegaloContent(lines[0].trim(), lines[1].trim(), lines[2].trim(), words, photo)
    }
}
