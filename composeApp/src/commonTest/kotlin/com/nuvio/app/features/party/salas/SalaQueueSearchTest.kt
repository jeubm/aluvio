package com.nuvio.app.features.party.salas

import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode

class SalaQueueSearchTest {
    @Test
    fun movieCandidateCarriesTitleAndPoster() {
        val item = MetaPreview(
            id = "tt0133093",
            type = "movie",
            name = "Matrix",
            poster = "https://example.com/poster.jpg",
        )
        val candidate = salaMovieCandidate(item)!!
        assertEquals("movie", candidate.media.kind)
        assertEquals("movie:tt0133093", candidate.media.contentId)
        assertEquals("tt0133093", candidate.media.editionId)
        assertEquals("Matrix", candidate.title)
        assertEquals("Matrix", candidate.meta.title)
        assertEquals("https://example.com/poster.jpg", candidate.meta.poster)
        assertNull(salaMovieCandidate(item.copy(type = "series")))
    }

    @Test
    fun episodeCandidateUsesPlaybackVideoId() {
        val show = MetaDetails(id = "tt0903747", type = "series", name = "Breaking Bad")
        val episode = MetaVideo(id = "ignored", title = "Pilot", season = 1, episode = 1)
        val candidate = salaEpisodeCandidate(show, episode)!!
        assertEquals("episode", candidate.media.kind)
        assertEquals("series:tt0903747", candidate.media.contentId)
        assertEquals(1, candidate.media.season)
        assertEquals(1, candidate.media.episode)
        assertEquals("tt0903747:1:1", candidate.media.editionId)
        assertEquals("Breaking Bad · ${localizedSeasonEpisodeCode(1, 1)}", candidate.title)
        assertEquals("Pilot", candidate.meta.episodeTitle)
    }

    @Test
    fun seasonsAndEpisodesAreSorted() {
        val meta = MetaDetails(
            id = "s",
            type = "series",
            name = "Show",
            videos = listOf(
                MetaVideo(id = "e3", title = "Three", season = 1, episode = 3),
                MetaVideo(id = "e1", title = "One", season = 1, episode = 1),
                MetaVideo(id = "e2", title = "Two", season = 2, episode = 1),
                MetaVideo(id = "extras", title = "Extras", season = null, episode = null),
            ),
        )
        assertEquals(listOf(1, 2), salaSeriesSeasons(meta))
        assertEquals(listOf("e1", "e3"), salaSeasonEpisodes(meta, 1).map { it.id })
        assertEquals(listOf("e2"), salaSeasonEpisodes(meta, 2).map { it.id })
    }

    @Test
    fun searchResultsKeepOnlyMoviesAndSeriesOnce() {
        val section = HomeCatalogSection(
            key = "k",
            title = "t",
            subtitle = "s",
            addonName = "a",
            target = CatalogTarget.Addon("https://example.com/manifest.json", "movie", "c"),
            items = listOf(
                MetaPreview("1", "movie", "Film"),
                MetaPreview("2", "series", "Show"),
                MetaPreview("3", "channel", "TV"),
                MetaPreview("1", "movie", "Film"),
            ),
        )
        assertEquals(listOf("movie:1", "series:2"), salaSearchItems(listOf(section)).map { "${it.type}:${it.id}" })
    }

    @Test
    fun emojiCatalogFallsBackToUnicodeWithoutImages() {
        assertTrue(SALA_EMOJI_TEXTS.size > 500)
        assertEquals(SALA_EMOJI_TEXTS.size, SALA_EMOJI_TEXTS.distinct().size)
        val fallback = salaEmojiEntries(emptyMap())
        assertEquals(SALA_EMOJI_TEXTS, fallback.map { it.text })
        assertTrue(fallback.all { it.file == null })
        val withImages = salaEmojiEntries(parseEmojiMap("😀\tgrinning_face.webp\nbroken\n😂\tlaugh.webp"))
        assertEquals("grinning_face.webp", withImages.first { it.text == "😀" }.file)
        assertEquals("laugh.webp", withImages.first { it.text == "😂" }.file)
        assertNull(withImages.first { it.text == "🐱" }.file)
    }
}
