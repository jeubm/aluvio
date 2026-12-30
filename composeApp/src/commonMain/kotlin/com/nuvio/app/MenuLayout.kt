package com.nuvio.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.features.settings.ThemeSettingsStorage
import com.nuvio.app.features.media.MediaPages

/** A page that can sit in the bottom bar, under "More", or nowhere. Without a [tab] it opens a screen. */
internal enum class MenuPage(val id: String, val tab: AppScreenTab?) {
    Home("home", AppScreenTab.Home),
    Search("search", AppScreenTab.Search),
    YouTube("youtube", AppScreenTab.YouTube),
    Music("music", AppScreenTab.Music),
    Library("library", AppScreenTab.Library),
    Downloads("downloads", null),
    Calendar("calendar", null),
    Profile("profile", AppScreenTab.Settings),
    ;

    /** Home and Profile are always in the bar: Profile is the way back to this setting. */
    val fixed: Boolean get() = this == Home || this == Profile
}

internal enum class MenuPlace(val id: String) { Bar("bar"), More("more"), Off("off") }

internal data class MenuLayout(val order: List<MenuPage>, val places: Map<MenuPage, MenuPlace>) {
    fun place(page: MenuPage): MenuPlace = places.getValue(page)

    fun pages(place: MenuPlace, available: Set<MenuPage>): List<MenuPage> =
        order.filter { it in available && place(it) == place }

    /** Puts [page] in [place]. A full bar sends its last pages to "More"; they are returned too. */
    fun withPlace(page: MenuPage, place: MenuPlace, available: Set<MenuPage>): Pair<MenuLayout, List<MenuPage>> {
        if (page.fixed) return this to emptyList()
        return copy(places = places + (page to place)).fit(available, keep = page)
    }

    /** Reorders; Home stays first. Null when nothing changes. */
    fun move(from: MenuPage, to: MenuPage): MenuLayout? {
        if (from == to || from == MenuPage.Home || to == MenuPage.Home) return null
        val target = order.indexOf(to)
        return copy(order = order.toMutableList().apply { remove(from); add(target, from) })
    }

    fun encode(): String = order.joinToString(",") { "${it.id}:${place(it).id}" }

    private fun fit(available: Set<MenuPage>, keep: MenuPage?): Pair<MenuLayout, List<MenuPage>> {
        var layout = this
        val moved = mutableListOf<MenuPage>()
        // "More" takes one of the slots as soon as it has something in it.
        while (layout.pages(MenuPlace.Bar, available).size +
            (if (layout.pages(MenuPlace.More, available).isEmpty()) 0 else 1) > MAX_SLOTS
        ) {
            val out = layout.pages(MenuPlace.Bar, available).lastOrNull { !it.fixed && it != keep } ?: break
            layout = layout.copy(places = layout.places + (out to MenuPlace.More))
            moved += out
        }
        return layout to moved
    }

    companion object {
        const val MAX_SLOTS = 6

        val Default = MenuLayout(
            order = MenuPage.entries.toList(),
            places = MenuPage.entries.associateWith {
                if (it == MenuPage.Downloads || it == MenuPage.Calendar) MenuPlace.Off else MenuPlace.Bar
            },
        )

        fun decode(raw: String?): MenuLayout {
            val saved = LinkedHashMap<MenuPage, MenuPlace>()
            raw.orEmpty().split(',').forEach { part ->
                val page = MenuPage.entries.firstOrNull { it.id == part.substringBefore(':') } ?: return@forEach
                saved[page] = MenuPlace.entries.firstOrNull { it.id == part.substringAfter(':', "") }
                    ?: Default.place(page)
            }
            val order = (listOf(MenuPage.Home) + saved.keys + MenuPage.entries).distinct()
            val places = order.associateWith {
                if (it.fixed) MenuPlace.Bar else saved[it] ?: Default.place(it)
            }
            return MenuLayout(order, places).fit(MenuPage.entries.toSet(), keep = null).first
        }
    }
}

/** The bar's setup, kept on this device for each profile. */
internal object MenuSettings {
    private const val ROW_KEY = "menu-row:"
    private var revision by mutableIntStateOf(0)

    /** Reading it inside composition (or a lazy list builder) follows later changes. */
    fun layout(): MenuLayout {
        revision
        return MenuLayout.decode(ThemeSettingsStorage.loadMenuLayout())
    }

    val availablePages: Set<MenuPage>
        get() = MenuPage.entries.filter {
            MediaPages.content != null || (it != MenuPage.YouTube && it != MenuPage.Music)
        }.toSet()

    fun save(layout: MenuLayout) {
        ThemeSettingsStorage.saveMenuLayout(layout.encode())
        revision++
    }

    fun rowKey(page: MenuPage): String = ROW_KEY + page.id

    fun isRowKey(key: String): Boolean = key.startsWith(ROW_KEY)

    fun moveByKey(fromKey: String, toKey: String): Boolean {
        val from = MenuPage.entries.firstOrNull { rowKey(it) == fromKey } ?: return false
        val to = MenuPage.entries.firstOrNull { rowKey(it) == toKey } ?: return false
        save(layout().move(from, to) ?: return false)
        return true
    }
}
