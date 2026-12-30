package com.nuvio.app.features.tmdb

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

class StandaloneTmdbIdTest {
    // "More like this" opens titles by their IMDb id, so TMDB must accept it too.
    @Test
    fun imdbAndTmdbIdsReachTmdb() = runBlocking {
        val lookup: suspend (String, String) -> String? = { id, _ -> if (id == "tt0111161") "278" else id.removePrefix("tmdb:") }
        assertEquals(278, TmdbMetadataService.standaloneTmdbId("tt0111161", "movie", lookup))
        assertEquals(550, TmdbMetadataService.standaloneTmdbId("tmdb:550", "movie", lookup))
        assertNull(TmdbMetadataService.standaloneTmdbId("kitsu:12", "series", lookup))
    }
}
