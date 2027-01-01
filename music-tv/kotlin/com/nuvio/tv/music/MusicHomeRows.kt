package com.nuvio.tv.music

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nuvio.tv.R
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.screens.settings.SettingsActionRow

/** The rows of Music Home, in their default order. Ids match the phone's where both have the row. */
internal enum class MusicHomeRow(val id: String, @StringRes val nameRes: Int) {
    QUICK_PICKS("quick", R.string.music_home_quick_picks),
    MADE_FOR_YOU("made", R.string.music_home_daily_mixes),
    JUMP_BACK("jump", R.string.music_home_jump_back),
    ON_REPEAT("repeat", R.string.music_home_on_repeat),
    BECAUSE("because", R.string.music_home_row_because),
    FORGOTTEN("forgotten", R.string.music_home_forgotten),
    PLAYLISTS("playlists", R.string.music_home_your_playlists),
    ACCOUNT("account", R.string.music_home_from_account),
    SERVICE("service", R.string.music_home_from_youtube),
}

internal data class MusicHomeLayout(
    val order: List<MusicHomeRow> = MusicHomeRow.entries,
    val hidden: Set<MusicHomeRow> = emptySet(),
) {
    val visible: List<MusicHomeRow> get() = order.filterNot { it in hidden }

    fun moved(row: MusicHomeRow, by: Int): MusicHomeLayout {
        val from = order.indexOf(row)
        val to = (from + by).coerceIn(0, order.lastIndex)
        return copy(order = order.toMutableList().apply { removeAt(from); add(to, row) })
    }

    companion object {
        /** Ids the other app has and this one does not are skipped; new rows go to the end. */
        fun of(order: String, hidden: String): MusicHomeLayout {
            fun rows(text: String) = text.split(',').mapNotNull { id -> MusicHomeRow.entries.firstOrNull { it.id == id } }
            return MusicHomeLayout((rows(order) + MusicHomeRow.entries).distinct(), rows(hidden).toSet())
        }
    }
}

/** Kept per profile, in the phone's file, so its backup carries over. */
internal object MusicHomeRows {
    private fun prefs(context: Context, profile: Int) =
        context.getSharedPreferences("nuvio_music_home_rows_p$profile", Context.MODE_PRIVATE)

    fun load(context: Context, profile: Int): MusicHomeLayout = prefs(context, profile).let {
        MusicHomeLayout.of(it.getString("order", "").orEmpty(), it.getString("hidden", "").orEmpty())
    }

    fun save(context: Context, profile: Int, layout: MusicHomeLayout) = prefs(context, profile).edit()
        .putString("order", layout.order.joinToString(",") { it.id })
        .putString("hidden", layout.hidden.joinToString(",") { it.id })
        .apply()
}

/** OK on a row opens hide, move up and move down. */
@Composable
internal fun MusicHomeRowsDialog(layout: MusicHomeLayout, onChange: (MusicHomeLayout) -> Unit, onDismiss: () -> Unit) {
    var open by remember { mutableStateOf<MusicHomeRow?>(null) }
    NuvioDialog(onDismiss = onDismiss, title = stringResource(R.string.music_home_organize)) {
        LazyColumn(Modifier.heightIn(max = 340.dp)) {
            items(layout.order, key = { it.id }) { row ->
                val hidden = row in layout.hidden
                Column {
                    SettingsActionRow(
                        title = stringResource(row.nameRes),
                        subtitle = null,
                        value = if (hidden) stringResource(R.string.music_home_row_hidden) else null,
                        onClick = { open = if (open == row) null else row },
                    )
                    if (open == row) Column(Modifier.padding(start = 16.dp)) {
                        SettingsActionRow(
                            title = stringResource(if (hidden) R.string.music_home_row_show else R.string.music_home_row_hide),
                            subtitle = null,
                            onClick = { onChange(layout.copy(hidden = if (hidden) layout.hidden - row else layout.hidden + row)) },
                        )
                        SettingsActionRow(title = stringResource(R.string.music_home_row_up), subtitle = null, onClick = { onChange(layout.moved(row, -1)) })
                        SettingsActionRow(title = stringResource(R.string.music_home_row_down), subtitle = null, onClick = { onChange(layout.moved(row, 1)) })
                    }
                }
            }
        }
    }
}
