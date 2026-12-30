package com.nuvio.app.features.party.salas

import kotlin.test.Test
import kotlin.test.assertEquals

class RecentSalasTest {
    @Test
    fun keepsTheNewestFiveWithoutRepeats() {
        var list = emptyList<RecentSala>()
        (1..6).forEach { list = RecentSalas.push(list, RecentSala("AAAAAAA$it", "Sala\t$it")) }
        list = RecentSalas.push(list, RecentSala("AAAAAAA4", ""))
        assertEquals(listOf("AAAAAAA4", "AAAAAAA6", "AAAAAAA5", "AAAAAAA3", "AAAAAAA2"), list.map { it.code })
        assertEquals("Sala6", RecentSalas.decode(RecentSalas.encode(list))[1].title)
        assertEquals("", RecentSalas.decode(RecentSalas.encode(list))[0].title)
    }
}
