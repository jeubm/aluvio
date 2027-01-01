package com.nuvio.tv.ui.screens.detail

import androidx.compose.runtime.staticCompositionLocalOf
import com.nuvio.tv.core.party.PartyMedia
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.Video

/** The show whose page is open, for the episode menu's "watch together". */
internal val LocalSalaShow = staticCompositionLocalOf<Meta?> { null }

/** A movie, or one episode of a show; a show without an episode goes as itself. */
internal fun Meta.toPartyMedia(episode: Video? = null): PartyMedia = PartyMedia(
    type = apiType,
    metaId = id,
    metaType = apiType,
    videoId = episode?.id ?: id,
    season = episode?.season,
    episode = episode?.episode,
    title = name,
    episodeTitle = episode?.title,
    description = episode?.overview ?: description,
    poster = poster,
    background = backdropUrl,
    logo = logo,
)
