package com.nuvio.tv.ui.screens.home

import com.nuvio.tv.R
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.youtube.YouTubeProgress
import com.nuvio.tv.youtube.YouTubeSettings

/** Marks the row and its items: they open the YouTube player, never a title page. */
internal const val YOUTUBE_HOME_ADDON = "aluvio.youtube"

/** The videos left unfinished on the YouTube page, when its settings ask for them on Home. */
internal fun HomeViewModel.youTubeHomeRow(): CatalogRow? {
    if (!com.nuvio.tv.mediaextras.MediaPrefs.settings.videosEnabled) return null
    val profile = profileManager.activeProfileId.value
    if (!YouTubeSettings.homeEnabled(appContext, profile)) return null
    val items = YouTubeProgress.unfinished(appContext, profile).take(20).map { video ->
        MetaPreview(
            id = video.contentId,
            type = ContentType.fromString("movie"),
            rawType = "movie",
            name = video.title,
            poster = video.posterOrStill,
            posterShape = PosterShape.LANDSCAPE,
            background = video.posterOrStill,
            logo = null,
            description = video.channel,
            releaseInfo = null,
            imdbRating = null,
            genres = emptyList(),
        )
    }
    if (items.isEmpty()) return null
    return CatalogRow(
        addonId = YOUTUBE_HOME_ADDON,
        addonName = "YouTube",
        addonBaseUrl = YOUTUBE_HOME_ADDON,
        catalogId = "unfinished",
        catalogName = appContext.getString(R.string.youtube_home_row),
        type = ContentType.fromString("movie"),
        rawType = "movie",
        items = items,
        hasMore = false,
    )
}
