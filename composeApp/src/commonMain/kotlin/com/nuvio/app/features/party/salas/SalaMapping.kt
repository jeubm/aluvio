package com.nuvio.app.features.party.salas

import com.nuvio.app.features.party.PartyMedia
import com.nuvio.app.features.party.PartySource

// Between the player's idea of a video and the neutral one the rooms server accepts.

private val NEUTRAL = Regex("[A-Za-z0-9][A-Za-z0-9:._-]{0,159}")

private fun String?.neutral(): String? = this?.takeIf { NEUTRAL.matches(it) }

private fun String?.label(max: Int = 120): String? =
    this?.map { if (it.isISOControl()) ' ' else it }?.joinToString("")?.trim()?.take(max)?.trim()?.takeIf { it.isNotEmpty() }

private fun String?.image(): String? =
    this?.takeIf { it.startsWith("https://") && it.length <= 512 && it.none(Char::isWhitespace) && '@' !in it.substringAfter("//").substringBefore('/') }

/** Null when the ids cannot travel (an addon that uses URLs as ids). */
internal fun PartyMedia.toSalaMedia(): SalaMedia? {
    val contentId = "$metaType:$metaId".neutral() ?: return null
    if (metaId.isBlank()) return null
    val episodic = season != null && episode != null
    return SalaMedia(
        kind = if (episodic) "episode" else "movie",
        providerId = "stremio",
        contentId = contentId,
        season = season.takeIf { episodic },
        episode = episode.takeIf { episodic },
        // Some addons use a video id of their own, so it travels too.
        editionId = videoId.neutral(),
    )
}

internal fun PartyMedia.toSalaMeta(): SalaMeta = SalaMeta(
    title = title.label(),
    episodeTitle = episodeTitle.label(),
    poster = poster.image(),
    background = background.image(),
    logo = logo.image(),
    description = description.label(600),
    source = source?.let {
        SalaSource(
            infoHash = it.infoHash.label(),
            fileIdx = it.fileIdx?.takeIf { index -> index >= 0 },
            filename = it.filename.label()?.takeIf { name -> "://" !in name },
            videoSize = it.videoSize?.takeIf { size -> size >= 0 },
            bingeGroup = it.bingeGroup.label()?.takeIf { group -> "://" !in group },
            name = it.name.label()?.takeIf { name -> "://" !in name },
        )
    },
)

/** A room with nothing, or a YouTube video, has no media the film player can match. */
internal val NO_PARTY_MEDIA = PartyMedia(type = "", metaId = "", metaType = "")

internal fun SalaPlayback.toPartyMedia(): PartyMedia {
    val media = media ?: return NO_PARTY_MEDIA
    if (media.kind == "youtube") return NO_PARTY_MEDIA.copy(title = meta?.title ?: "YouTube")
    val contentId = media.contentId ?: return NO_PARTY_MEDIA
    val type = contentId.substringBefore(':')
    val id = contentId.substringAfter(':')
    return PartyMedia(
        type = type,
        metaId = id,
        metaType = type,
        videoId = media.editionId
            ?: if (media.season != null && media.episode != null) "$id:${media.season}:${media.episode}" else id,
        season = media.season,
        episode = media.episode,
        title = meta?.title ?: id,
        episodeTitle = meta?.episodeTitle,
        description = meta?.description,
        poster = meta?.poster,
        background = meta?.background,
        logo = meta?.logo,
        source = meta?.source?.let {
            PartySource(
                infoHash = it.infoHash,
                fileIdx = it.fileIdx,
                filename = it.filename,
                videoSize = it.videoSize,
                bingeGroup = it.bingeGroup,
                name = it.name,
            )
        },
    )
}

/** A short message made only of pictograms (and the marks that join or colour them). */
internal fun isOnlyEmoji(text: String): Boolean = text.trim().let { trimmed ->
    trimmed.length in 1..12 && trimmed.all { it.isSurrogate() || it.code in PICTOGRAMS || it.code == 0x2B50 || it.code == 0x200D || it.code == 0xFE0F } &&
        trimmed.any { it.isSurrogate() || it.code in PICTOGRAMS || it.code == 0x2B50 }
}

private val PICTOGRAMS = 0x2600..0x27BF
