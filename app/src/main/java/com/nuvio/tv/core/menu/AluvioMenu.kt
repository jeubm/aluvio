package com.nuvio.tv.core.menu

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Which buttons the side menu shows and in what order; kept on this TV. */
internal data class AluvioMenuLayout(val order: List<String> = emptyList(), val hidden: Set<String> = emptySet())

/** All pages in the saved order. One the order does not know yet stays after its usual neighbour. */
internal fun <T : Any> orderedMenu(pages: List<T>, order: List<String>, route: (T) -> String): List<T> {
    val result = order.mapNotNull { saved -> pages.firstOrNull { route(it) == saved } }.toMutableList()
    pages.forEachIndexed { index, page ->
        if (page !in result) {
            val previous = pages.getOrNull(index - 1)
            result.add(if (previous == null) 0 else result.indexOf(previous) + 1, page)
        }
    }
    return result
}

/** Moves a route one place; [routes] is the list on screen, which may lack pages switched off elsewhere. */
internal fun movedMenu(layout: AluvioMenuLayout, routes: List<String>, route: String, step: Int): AluvioMenuLayout {
    val from = routes.indexOf(route)
    val to = from + step
    if (from < 0 || to !in routes.indices) return layout
    val order = routes.toMutableList().apply { add(to, removeAt(from)) }
    return layout.copy(order = order + layout.order.filterNot { it in order })
}

internal object AluvioMenu {
    /** Every page the menu could show right now, with its name; the activity fills it. */
    var pages by mutableStateOf(emptyList<Pair<String, String>>())
    var layout by mutableStateOf(AluvioMenuLayout())
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("aluvio_menu", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val saved = prefs(context)
        layout = AluvioMenuLayout(
            order = saved.getString("order", "").orEmpty().split('\n').filter { it.isNotEmpty() },
            hidden = saved.getStringSet("hidden", emptySet()).orEmpty().toSet(),
        )
    }

    fun save(context: Context, next: AluvioMenuLayout) {
        layout = next
        prefs(context).edit().putString("order", next.order.joinToString("\n")).putStringSet("hidden", next.hidden).apply()
    }
}
