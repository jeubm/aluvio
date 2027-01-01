package com.aluvio.salas

/** Longest key of the map, in UTF-16 units. */
private const val MAX_KEY = 16
private const val JOINER = '\u200D'

/**
 * Where the text has an emoji with a Teams image. A sequence missing from the map stays whole for
 * the phone's font instead of being drawn in pieces.
 */
fun emojiSpans(text: String, map: Map<String, String>): List<Pair<IntRange, String>> {
    val spans = mutableListOf<Pair<IntRange, String>>()
    var start = 0
    while (start < text.length) {
        val length = (minOf(MAX_KEY, text.length - start) downTo 1)
            .firstOrNull { text.substring(start, start + it) in map }
        if (length == null) {
            start++
            continue
        }
        val end = start + length
        val partOfLonger = (end < text.length && (text[end] == JOINER || isSkinTone(text, end))) ||
            (start > 0 && text[start - 1] == JOINER)
        if (!partOfLonger) spans += (start until end) to map.getValue(text.substring(start, end))
        start = end
    }
    return spans
}

private fun isSkinTone(text: String, at: Int): Boolean =
    text[at] == '\uD83C' && at + 1 < text.length && text[at + 1] in '\uDFFB'..'\uDFFF'

fun parseEmojiMap(text: String): Map<String, String> =
    text.lineSequence()
        .mapNotNull { line -> line.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }
        .toMap()
