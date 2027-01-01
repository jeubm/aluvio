package com.nuvio.tv.core.party

// Shared with the phone: compartido/src.

internal fun emojiSpans(text: String, map: Map<String, String>): List<Pair<IntRange, String>> =
    com.aluvio.salas.emojiSpans(text, map)

internal fun parseEmojiMap(text: String): Map<String, String> = com.aluvio.salas.parseEmojiMap(text)
