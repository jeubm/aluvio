package com.nuvio.app.features.party.salas

/** The last rooms this phone was in, so getting back in needs no code. */
internal data class RecentSala(val code: String, val title: String)

object RecentSalas {
    /** The platform sets these at start-up. */
    var read: () -> String = { "" }
    var write: (String) -> Unit = {}

    internal fun list(): List<RecentSala> = decode(read())

    internal fun remember(code: String, title: String) = write(encode(push(list(), RecentSala(code, title))))

    internal fun forget(code: String) = write(encode(list().filterNot { it.code == code }))

    internal fun push(current: List<RecentSala>, entry: RecentSala): List<RecentSala> =
        (listOf(entry) + current.filterNot { it.code == entry.code }).take(5)

    internal fun encode(list: List<RecentSala>): String =
        list.joinToString("\n") { "${it.code}\t${it.title.filterNot { char -> char == '\t' || char == '\n' }}" }

    internal fun decode(text: String): List<RecentSala> = text.lineSequence()
        .mapNotNull { line -> line.split('\t').takeIf { it.size == 2 && it[0].length == 8 }?.let { RecentSala(it[0], it[1]) } }
        .toList()
}
