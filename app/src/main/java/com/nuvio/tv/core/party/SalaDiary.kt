package com.nuvio.tv.core.party

import android.content.SharedPreferences

internal data class SalaDiaryEntry(
    val id: String,
    val title: String,
    val poster: String,
    val watchedAtMs: Long,
    val people: String,
    val stars: Int = 0,
    val note: String = "",
)

/** What this TV watched in rooms. Same line format as the phone's, so its backup carries over. */
internal object SalaDiary {
    private const val KEY = "diary"

    fun list(store: SharedPreferences): List<SalaDiaryEntry> = decode(store.getString(KEY, "").orEmpty())

    fun record(store: SharedPreferences, code: String, title: String, episode: String?, atMs: Long, people: List<String>) {
        val full = listOfNotNull(title, episode).joinToString(" · ").clean().take(200)
        val id = "${code.uppercase()}|${atMs / 86_400_000L}|$full"
        val current = list(store)
        if (current.any { it.id == id }) return
        save(store, listOf(SalaDiaryEntry(id, full, "", atMs, people.joinToString(", ").clean().take(300))) + current)
    }

    fun rate(store: SharedPreferences, id: String, stars: Int) =
        save(store, list(store).map { if (it.id == id) it.copy(stars = stars.coerceIn(0, 5)) else it })

    private fun save(store: SharedPreferences, list: List<SalaDiaryEntry>) =
        store.edit().putString(KEY, encode(list.take(100))).apply()

    fun encode(list: List<SalaDiaryEntry>): String = list.joinToString("\n") {
        listOf(it.id, it.title, it.poster, it.watchedAtMs.toString(), it.people, it.stars.toString(), it.note)
            .joinToString("\t") { part -> part.clean() }
    }

    fun decode(text: String): List<SalaDiaryEntry> = text.lineSequence().mapNotNull { line ->
        val part = line.split('\t')
        if (part.size != 7 || part[0].isEmpty()) return@mapNotNull null
        val at = part[3].toLongOrNull() ?: return@mapNotNull null
        SalaDiaryEntry(part[0], part[1], part[2], at, part[4], part[5].toIntOrNull()?.coerceIn(0, 5) ?: 0, part[6])
    }.toList()

    private fun String.clean() = replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
}
