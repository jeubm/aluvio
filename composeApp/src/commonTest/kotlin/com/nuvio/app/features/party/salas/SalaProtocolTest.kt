package com.nuvio.app.features.party.salas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.encodeToString

class SalaProtocolTest {
    @Test
    fun decodesASnapshotAndIgnoresUnknownFields() {
        val snapshot = SalaJson.decodeFromString<SalaSnapshot>(
            """{"v":1,"roomId":"r","inviteCode":"A1B2C3D4","hostId":"m","topic":null,"new":1,
               "members":[{"id":"m","name":"Ana","connected":true,"status":"behind","behindMs":900}],
               "playback":{"media":{"kind":"youtube","videoId":"8cvhmP00Kw0"},"playing":true,"revision":3},
               "queue":[]}""",
        )
        assertEquals("youtube", snapshot.playback.media?.kind)
        assertEquals(900L, snapshot.members.single().behindMs)
    }

    @Test
    fun mediaNeverSendsNullFields() {
        assertEquals(
            """{"kind":"youtube","videoId":"abc"}""",
            SalaJson.encodeToString(SalaMedia(kind = "youtube", videoId = "abc")),
        )
    }

    @Test
    fun projectsThePositionOnlyWhilePlaying() {
        val playback = SalaPlayback(durationMs = 10_000, positionMs = 2_000, anchorServerMs = 100, rate = 2f, playing = true)
        assertEquals(4_000, playback.positionAt(1_100))
        assertEquals(10_000, playback.positionAt(100_000))
        assertEquals(2_000, playback.positionAt(0))
        assertEquals(2_000, playback.copy(playing = false).positionAt(100_000))
    }

    @Test
    fun readsTheVideoFromAYouTubeLink() {
        assertEquals("8cvhmP00Kw0", youtubeIdOf("https://youtu.be/8cvhmP00Kw0?si=x"))
        assertEquals("8cvhmP00Kw0", youtubeIdOf("https://m.youtube.com/watch?app=desktop&v=8cvhmP00Kw0"))
        assertEquals("8cvhmP00Kw0", youtubeIdOf("https://youtube.com/shorts/8cvhmP00Kw0"))
        assertEquals(null, youtubeIdOf("https://example.com/watch?v=8cvhmP00Kw0"))
    }

    @Test
    fun replacesOnlyWholeEmoji() {
        val map = mapOf("🐱" to "cat.webp", "👍" to "up.webp", "👩" to "woman.webp")
        assertEquals(listOf((4..5) to "cat.webp"), emojiSpans("hey 🐱!", map))
        assertEquals(emptyList(), emojiSpans("👍🏽", map))
        assertEquals(emptyList(), emojiSpans("👩‍🚀", map))
    }
}
