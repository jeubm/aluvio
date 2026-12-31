package com.nuvio.app.features.party.salas

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import nuvio.composeapp.generated.resources.Res

/** Longest key of the map, in UTF-16 units. */
private const val MAX_KEY = 16
private const val JOINER = '\u200D'

/**
 * Where the text has an emoji with a Teams image. A sequence missing from the map stays whole for
 * the phone's font instead of being drawn in pieces.
 */
internal fun emojiSpans(text: String, map: Map<String, String>): List<Pair<IntRange, String>> {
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

internal fun parseEmojiMap(text: String): Map<String, String> =
    text.lineSequence()
        .mapNotNull { line -> line.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }
        .toMap()

internal data class SalaEmojiEntry(val text: String, val file: String?)

internal fun salaEmojiEntries(map: Map<String, String>): List<SalaEmojiEntry> =
    SALA_EMOJI_TEXTS.map { text -> SalaEmojiEntry(text, map[text]) }

private var cachedMap: Map<String, String>? = null
private var cachedCatalog: List<SalaEmojiEntry>? = null

internal suspend fun loadEmojiMap(): Map<String, String> = cachedMap ?: runCatching {
    parseEmojiMap(Res.readBytes("files/emoji/map.tsv").decodeToString())
}.getOrDefault(emptyMap()).also { cachedMap = it }

internal suspend fun loadSalaEmojiCatalog(): List<SalaEmojiEntry> =
    cachedCatalog ?: salaEmojiEntries(loadEmojiMap()).also { cachedCatalog = it }

@Composable
internal fun SalaEmojiGlyph(entry: SalaEmojiEntry, modifier: Modifier = Modifier) {
    val file = entry.file
    if (file != null) {
        AsyncImage(Res.getUri("files/emoji/$file"), contentDescription = entry.text, modifier = modifier)
    } else {
        Text(entry.text, modifier = modifier, style = MaterialTheme.typography.headlineSmall)
    }
}

/** The still image stays until the animated one arrives, and for good when offline. */
@Composable
private fun AnimatedEmoji(file: String) {
    var animated by remember(file) { mutableStateOf(false) }
    // Too big for the APK: the rooms server hands them to members, Coil keeps them by URL.
    val context = LocalPlatformContext.current
    val request = remember(file) {
        ImageRequest.Builder(context)
            .data("$SALAS_URL/emoji/$file")
            .httpHeaders(NetworkHeaders.Builder().set("Authorization", SalaSession.authorization.orEmpty()).build())
            .build()
    }
    Box(Modifier.fillMaxSize()) {
        if (!animated) AsyncImage(Res.getUri("files/emoji/$file"), contentDescription = null, modifier = Modifier.fillMaxSize())
        AsyncImage(request, contentDescription = null, modifier = Modifier.fillMaxSize(), onSuccess = { animated = true })
    }
}

/** Aluvio's own drawings, sent as a whole message such as `[sticker:amor]`. */
internal val SALA_STICKERS = listOf("hola", "amor", "jaja", "wow", "triste", "palomitas", "pausa", "zzz")

internal fun stickerMessage(name: String): String = "[sticker:$name]"

internal fun stickerOf(text: String): String? =
    text.removeSurrounding("[sticker:", "]").takeIf { it != text && it in SALA_STICKERS }

@Composable
internal fun SalaSticker(name: String, modifier: Modifier = Modifier) {
    AsyncImage(Res.getUri("files/stickers/$name.webp"), contentDescription = name, modifier = modifier.size(120.dp))
}

internal data class SalaMention(val range: IntRange, val mine: Boolean)

/** Text with the Teams images in place of the phone's emoji, and mentions highlighted. */
@Composable
internal fun SalaText(text: String, mentions: List<SalaMention> = emptyList()) {
    stickerOf(text)?.let {
        SalaSticker(it)
        return
    }
    val map by produceState(cachedMap.orEmpty()) { value = loadEmojiMap() }
    val spans = remember(text, map) { emojiSpans(text, map) }
    val primary = MaterialTheme.colorScheme.primary
    val annotated = buildAnnotatedString {
        var from = 0
        spans.forEach { (range, file) ->
            append(text.substring(from, range.first))
            // The original characters stay as the text read aloud and copied.
            appendInlineContent(file, text.substring(range.first, range.last + 1))
            from = range.last + 1
        }
        append(text.substring(from))
        val end = text.length
        mentions.forEach { mention ->
            val start = mention.range.first.coerceIn(0, end)
            val stop = (mention.range.last + 1).coerceIn(start, end)
            if (start < stop) addStyle(
                if (mention.mine) SpanStyle(color = primary, background = primary.copy(alpha = 0.28f), fontWeight = FontWeight.Bold)
                else SpanStyle(color = primary, fontWeight = FontWeight.SemiBold),
                start,
                stop,
            )
        }
    }
    val inline = spans.associate { (_, file) ->
        file to InlineTextContent(Placeholder(1.4.em, 1.4.em, PlaceholderVerticalAlign.TextCenter)) {
            AnimatedEmoji(file)
        }
    }
    Text(annotated, inlineContent = inline)
}
