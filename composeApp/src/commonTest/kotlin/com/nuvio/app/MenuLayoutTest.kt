package com.nuvio.app

import kotlin.test.Test
import kotlin.test.assertEquals

class MenuLayoutTest {
    private val all = MenuPage.entries.toSet()

    @Test
    fun defaultKeepsTodaysBar() {
        assertEquals(
            listOf("home", "search", "youtube", "music", "library", "profile"),
            MenuLayout.decode(null).pages(MenuPlace.Bar, all).map { it.id },
        )
    }

    @Test
    fun fullBarMakesRoomForMore() {
        val (layout, moved) = MenuLayout.Default.withPlace(MenuPage.Downloads, MenuPlace.Bar, all)
        assertEquals(listOf(MenuPage.Library, MenuPage.Music), moved)
        assertEquals(MenuLayout.MAX_SLOTS - 1, layout.pages(MenuPlace.Bar, all).size)
        assertEquals(layout, MenuLayout.decode(layout.encode()))
    }

    @Test
    fun fixedPagesStayAndBadDataIsIgnored() {
        val layout = MenuLayout.decode("profile:off,home:more,nope:bar,search:??")
        assertEquals(MenuPage.Home, layout.order.first())
        assertEquals(MenuPlace.Bar, layout.place(MenuPage.Profile))
        assertEquals(MenuPlace.Bar, layout.place(MenuPage.Search))
        assertEquals(all, layout.order.toSet())
    }
}
