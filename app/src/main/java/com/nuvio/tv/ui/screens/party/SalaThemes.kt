package com.nuvio.tv.ui.screens.party

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.R
import com.nuvio.tv.core.party.SalaSession
import com.nuvio.tv.ui.theme.LocalNuvioColors
import com.nuvio.tv.ui.theme.NuvioColorScheme
import com.nuvio.tv.ui.theme.NuvioTheme

/** The phone's room themes (SalaPalette); null colours keep the app's own. */
internal data class SalaTheme(val id: String, val label: Int, val accent: Color?, val background: Color?)

internal object SalaThemes {
    private val all = listOf(
        SalaTheme("app", R.string.sala_theme_app, null, null),
        SalaTheme("clasico", R.string.sala_theme_clasico, Color(0xFFE8A91C), Color(0xFF17130B)),
        SalaTheme("noche", R.string.sala_theme_noche, Color(0xFF7C9CFF), Color(0xFF0A1020)),
        SalaTheme("bosque", R.string.sala_theme_bosque, Color(0xFF4FD18B), Color(0xFF0A1A11)),
        SalaTheme("atardecer", R.string.sala_theme_atardecer, Color(0xFFFF8A65), Color(0xFF1E0C14)),
    )
    private var changes by mutableIntStateOf(0)

    private fun prefs(context: Context) = context.getSharedPreferences("aluvio_sala", Context.MODE_PRIVATE)

    fun selected(context: Context, code: String): SalaTheme {
        changes // recompose whoever draws the room when the choice changes
        val id = prefs(context).getString("theme_$code", null)
        return all.firstOrNull { it.id == id } ?: all.first()
    }

    fun next(context: Context, code: String) {
        val following = all[(all.indexOf(selected(context, code)) + 1) % all.size]
        prefs(context).edit().putString("theme_$code", following.id).apply()
        changes++
    }
}

/** Opens the app's search, so something can be added from the title page. */
internal val LocalSalaSearch = compositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun SalaThemed(onSearch: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val room = SalaSession.state.collectAsStateWithLifecycle().value.room
    val theme = room?.let { SalaThemes.selected(context, it.inviteCode) }
    val accent = theme?.accent
    val background = theme?.background
    val colors = if (accent != null && background != null) {
        NuvioColorScheme(
            NuvioTheme.palette.copy(
                secondary = accent, secondaryVariant = accent, focusRing = accent,
                onSecondary = Color(0xFF111111), onSecondaryVariant = Color(0xFF111111),
                background = background, backgroundElevated = background, backgroundCard = background,
            )
        )
    } else {
        LocalNuvioColors.current
    }
    CompositionLocalProvider(LocalNuvioColors provides colors, LocalSalaSearch provides onSearch, content = content)
}
