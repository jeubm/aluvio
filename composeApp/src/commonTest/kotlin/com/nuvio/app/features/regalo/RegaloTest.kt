package com.nuvio.app.features.regalo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RegaloTest {
    @Test
    fun keepsTheWordsAsWritten() {
        val regalo = Regalo.parse("fecha\ntitulo\nfirma\nuno\n\ndosss!\n", "foto")
        assertEquals("uno\n\ndosss!", regalo?.words)
        assertEquals("firma", regalo?.signature)
        assertNull(Regalo.parse("fecha\ntitulo\nfirma", "foto"))
    }
}
