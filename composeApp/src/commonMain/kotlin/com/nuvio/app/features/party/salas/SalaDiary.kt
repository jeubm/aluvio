package com.nuvio.app.features.party.salas

internal data class SalaDiaryEntry(
    val id: String,
    val title: String,
    val poster: String?,
    val watchedAtMs: Long,
    val people: String,
    val stars: Int = 0,
    val note: String = "",
)

/** Local diary of what this phone watched in rooms, with its own rating and note. */
object SalaDiary {
    var read: () -> String = { "" }
    var write: (String) -> Unit = {}

    internal fun list(): List<SalaDiaryEntry> = decode(read())

    internal fun record(
        code: String,
        title: String,
        poster: String?,
        watchedAtMs: Long,
        people: List<String>,
        media: SalaMedia? = null,
    ) {
        val entry = SalaDiaryEntry(
            id = idOf(code, title, watchedAtMs, media),
            title = title.diaryClean().take(200),
            poster = poster?.diaryClean()?.take(512)?.takeIf { it.isNotEmpty() },
            watchedAtMs = watchedAtMs,
            people = people.joinToString(", ").diaryClean().take(300),
        )
        write(encode(push(list(), entry)))
    }

    internal fun edit(id: String, stars: Int, note: String): List<SalaDiaryEntry> {
        val updated = list().map { entry ->
            if (entry.id == id) entry.copy(stars = stars.coerceIn(0, 5), note = note.diaryClean().take(600)) else entry
        }
        write(encode(updated))
        return updated
    }

    internal fun dayOf(ms: Long): Long = ms / 86_400_000L

    internal fun idOf(code: String, title: String, watchedAtMs: Long, media: SalaMedia? = null): String {
        val mediaKey = media?.let {
            listOf(it.kind, it.providerId, it.contentId, it.season, it.episode, it.videoId, it.editionId)
                .joinToString(":") { part -> part?.toString().orEmpty() }
        }?.takeIf { it.any(Char::isLetterOrDigit) }
        return listOf(code.uppercase(), dayOf(watchedAtMs).toString(), mediaKey ?: title)
            .joinToString("|")
            .diaryClean()
    }

    internal fun push(current: List<SalaDiaryEntry>, entry: SalaDiaryEntry): List<SalaDiaryEntry> {
        val clean = entry.copy(
            id = entry.id.diaryClean(),
            title = entry.title.diaryClean(),
            poster = entry.poster?.diaryClean()?.takeIf { it.isNotEmpty() },
            people = entry.people.diaryClean(),
            stars = entry.stars.coerceIn(0, 5),
            note = entry.note.diaryClean(),
        )
        val existing = current.firstOrNull { it.id == clean.id }
        val merged = clean.copy(stars = existing?.stars ?: clean.stars, note = existing?.note ?: clean.note)
        return (listOf(merged) + current.filterNot { it.id == clean.id }).take(100)
    }

    internal fun encode(list: List<SalaDiaryEntry>): String = list.joinToString("\n") { entry ->
        listOf(
            entry.id,
            entry.title,
            entry.poster.orEmpty(),
            entry.watchedAtMs.toString(),
            entry.people,
            entry.stars.toString(),
            entry.note,
        ).joinToString("\t") { it.diaryClean() }
    }

    internal fun decode(text: String): List<SalaDiaryEntry> = text.lineSequence().mapNotNull { line ->
        val parts = line.split('\t')
        if (parts.size != 7 || parts[0].isEmpty()) return@mapNotNull null
        val watchedAtMs = parts[3].toLongOrNull() ?: return@mapNotNull null
        SalaDiaryEntry(
            id = parts[0],
            title = parts[1],
            poster = parts[2].takeIf { it.isNotEmpty() },
            watchedAtMs = watchedAtMs,
            people = parts[4],
            stars = parts[5].toIntOrNull()?.coerceIn(0, 5) ?: 0,
            note = parts[6],
        )
    }.toList()

    internal fun date(ms: Long): String {
        val z = dayOf(ms) + 719_468
        val era = (if (z >= 0) z else z - 146_096) / 146_097
        val doe = z - era * 146_097
        val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val day = doy - (153 * mp + 2) / 5 + 1
        val month = mp + if (mp < 10) 3 else -9
        val year = y + if (month <= 2) 1 else 0
        return "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
    }
}

private fun String.diaryClean(): String = replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
