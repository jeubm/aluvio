package com.nuvio.app.features.party.salas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SalaDiaryTest {
    private val media = SalaMedia(kind = "movie", providerId = "stremio", contentId = "movie:tt1")

    @Test
    fun keepsRatingAndNoteWhenTheSameWatchIsRecordedAgain() {
        val first = SalaDiaryEntry(
            id = "A1B2C3D4|19723|${media.contentId}",
            title = "Matrix",
            poster = "https://example.com/poster.jpg",
            watchedAtMs = 1_704_067_200_000,
            people = "Ana",
            stars = 4,
            note = "Great",
        )
        val once = SalaDiary.push(listOf(), first)
        val again = SalaDiary.push(once, first.copy(people = "Ana, Luis", stars = 0, note = ""))
        assertEquals(1, again.size)
        assertEquals("Ana, Luis", again.single().people)
        assertEquals(4, again.single().stars)
        assertEquals("Great", again.single().note)
    }

    @Test
    fun storesAndReadsTheDiaryWithoutTabsOrNewlines() {
        val entry = SalaDiaryEntry(
            id = "A1B2C3D4|19723|movie:tt1",
            title = "Line\tOne\nTwo",
            poster = "https://example.com/poster.jpg",
            watchedAtMs = 1_704_067_200_000,
            people = "Ana\r\nLuis",
            stars = 5,
            note = "Great\tfilm\nreally",
        )
        val decoded = SalaDiary.decode(SalaDiary.encode(listOf(entry))).single()
        assertEquals("Line One Two", decoded.title)
        assertEquals("Ana  Luis", decoded.people)
        assertEquals("Great film really", decoded.note)
        assertEquals(5, decoded.stars)
        assertEquals("https://example.com/poster.jpg", decoded.poster)
        assertEquals(1_704_067_200_000, decoded.watchedAtMs)
        assertEquals(emptyList<SalaDiaryEntry>(), SalaDiary.decode("bad line"))
    }

    @Test
    fun idIsPerRoomDayAndMediaNotPerMetaTitle() {
        val first = SalaDiary.idOf("a1b2c3d4", "Matrix", 1_704_067_200_000, media)
        val renamed = SalaDiary.idOf("A1B2C3D4", "The Matrix", 1_704_067_900_000, media)
        val nextDay = SalaDiary.idOf("A1B2C3D4", "Matrix", 1_704_153_600_000, media)
        assertEquals(first, renamed)
        assertTrue(first.startsWith("A1B2C3D4|19723|"))
        assertTrue(first != nextDay)
    }

    @Test
    fun formatsTheDiaryDateInUtc() {
        assertEquals("1970-01-01", SalaDiary.date(0))
        assertEquals("2024-01-01", SalaDiary.date(1_704_067_200_000))
    }
}
