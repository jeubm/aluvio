package com.nuvio.app.features.party.salas

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import com.nuvio.app.features.party.PartyMedia
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SalaMappingTest {
    private val episode = PartyMedia(
        type = "series",
        metaId = "tt1234567",
        metaType = "series",
        videoId = "tt1234567:2:5",
        season = 2,
        episode = 5,
        title = "Line one\nLine two",
        poster = "http://insecure/poster.jpg",
    )

    @Test
    fun theRoomRebuildsTheSameVideoKey() {
        val playback = SalaPlayback(media = episode.toSalaMedia(), meta = episode.toSalaMeta())
        assertEquals(episode.key, playback.toPartyMedia().key)
        assertEquals("tt1234567:2:5", playback.toPartyMedia().videoId)
    }

    @Test
    fun onlySendsWhatTheServerAccepts() {
        assertEquals("Line one Line two", episode.toSalaMeta().title)
        assertNull(episode.toSalaMeta().poster)
        assertNull(episode.copy(metaId = "https://addon/item").toSalaMedia())
    }

    @Test
    fun titlesComeFromMetaWhenQueueOrPlayingHasIt() {
        val meta = SalaMeta(title = "Matrix", poster = "https://example.com/poster.jpg")
        val media = SalaMedia(kind = "movie", providerId = "stremio", contentId = "movie:tt1")
        val queued = SalaSnapshot(
            roomId = "r",
            inviteCode = "A1B2C3D4",
            hostId = "m",
            queue = listOf(SalaQueueItem(id = "q", media = media, meta = meta)),
        )
        assertEquals("Matrix", queued.titleOf(media))
        val playing = queued.copy(playback = SalaPlayback(media = media, meta = meta))
        assertEquals("Matrix", playing.titleOf(media))
    }

    @Test
    fun onlyAnEmojiFloatsOverTheVideo() {
        assertTrue(isOnlyEmoji("🔥"))
        assertTrue(isOnlyEmoji(" ❤️ "))
        assertFalse(isOnlyEmoji("hola 🔥"))
        assertFalse(isOnlyEmoji("..."))
        assertFalse(isOnlyEmoji("12"))
        assertFalse(isOnlyEmoji("€"))
        assertFalse(isOnlyEmoji("→…"))
        assertTrue(isOnlyEmoji("⭐"))
    }
}
