package com.nuvio.app.features.party.salas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SalaMentionsTest {
    @Test
    fun suggestsAfterAtOnly() {
        assertEquals(SalaMentionQuery(5, "an"), mentionQuery("hola @an"))
        assertEquals(SalaMentionQuery(0, ""), mentionQuery("@"))
        assertEquals(SalaMentionQuery(5, "Ana M"), mentionQuery("hola @Ana M"))
        assertNull(mentionQuery("correo@ana"))
        assertNull(mentionQuery("hola @ana "))
        assertNull(mentionQuery("hola @ana\nresto"))
        assertEquals(SalaMentionQuery(10, "luis"), mentionQuery("hola @ana @luis"))
    }

    @Test
    fun highlightsWholeNamesAndMine() {
        val members = listOf(
            SalaMember("1", "Ana"),
            SalaMember("2", "Ana María"),
            SalaMember("3", "Luis"),
        )
        val text = "@Ana María y @ana, @Luis!"
        val mentions = mentionRanges(text, members, "1")
        assertEquals(listOf(0..9, 13..16, 19..23), mentions.map { it.range })
        assertEquals(listOf(false, true, false), mentions.map { it.mine })
        assertEquals(emptyList(), mentionRanges("@Anabel", members, "1"))
        assertEquals(emptyList(), mentionRanges("a@Luis", members, "1"))
    }

    @Test
    fun decodesPlaybackRequestAndAnswerEvents() {
        val ask = SalaJson.decodeFromString<SalaPlaybackRequest>(
            """{"v":1,"roomId":"r","requestId":"q","memberId":"m","memberName":"Ana",
               "command":{"kind":"seek","positionMs":30000}}""",
        )
        assertEquals("seek", ask.command.kind)
        assertEquals(30_000L, ask.command.positionMs)
        val answer = SalaJson.decodeFromString<SalaPlaybackAnswer>(
            """{"v":1,"roomId":"r","requestId":"q","accepted":false}""",
        )
        assertEquals(false, answer.accepted)
    }
}
