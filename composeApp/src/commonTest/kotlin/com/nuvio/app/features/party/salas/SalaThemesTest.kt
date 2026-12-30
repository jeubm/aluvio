package com.nuvio.app.features.party.salas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SalaThemesTest {
    @Test
    fun followsTheAppByDefaultAndOffersFourThemes() {
        assertEquals(null, SalaThemes.default.accent)
        assertEquals(5, SalaThemes.options.size)
        assertEquals(5, SalaThemes.options.map { it.id }.toSet().size)
        assertEquals(5, SalaThemes.options.map { it.accent }.toSet().size)
        assertEquals(5, SalaThemes.options.map { it.background }.toSet().size)
    }

    @Test
    fun keepsOneChoicePerRoom() {
        val stored = SalaThemes.encode(mapOf("a1b2c3d4" to "noche", "W8X9Y2Z3" to "bosque"))
        val decoded = SalaThemes.decode(stored)
        assertEquals("noche", decoded["A1B2C3D4"])
        assertEquals("bosque", decoded["W8X9Y2Z3"])
        assertEquals("noche", SalaThemes.byId(decoded["A1B2C3D4"]).id)
        assertEquals(emptyMap<String, String>(), SalaThemes.decode("bad\nA1B2C3D4\ttoo\tmany"))
    }

    @Test
    fun fallsBackToTheDefaultTheme() {
        assertEquals(SalaThemes.default.id, SalaThemes.byId(null).id)
        assertEquals(SalaThemes.default.id, SalaThemes.byId("unknown").id)
        assertTrue(SalaThemes.options.any { it.id == "clasico" })
    }
}
