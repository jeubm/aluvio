package com.nuvio.tv.core.menu

import org.junit.Assert.assertEquals
import org.junit.Test

class AluvioMenuTest {
    private val pages = listOf("home", "search", "library", "settings")

    @Test
    fun `saved order wins and new pages keep their place`() {
        assertEquals(pages, orderedMenu(pages, emptyList()) { it })
        assertEquals(listOf("library", "settings", "home", "search"), orderedMenu(pages, listOf("library", "home")) { it })
    }

    @Test
    fun `moving swaps neighbours and stops at the edges`() {
        val start = AluvioMenuLayout()
        assertEquals(listOf("search", "home", "library", "settings"), movedMenu(start, pages, "search", -1).order)
        assertEquals(start, movedMenu(start, pages, "home", -1))
        assertEquals(start, movedMenu(start, pages, "settings", 1))
    }
}
