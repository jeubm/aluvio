@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.menu.AluvioMenu
import com.nuvio.tv.core.menu.AluvioMenuLayout
import com.nuvio.tv.core.menu.movedMenu
import com.nuvio.tv.core.menu.orderedMenu
import com.nuvio.tv.ui.navigation.Screen
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.launch

/** One row per menu button: move it up or down, and switch it on or off. */
@Composable
internal fun MenuSettingsContent(initialFocusRequester: FocusRequester?) {
    val context = LocalContext.current
    val layout = AluvioMenu.layout
    val pages = orderedMenu(AluvioMenu.pages, layout.order) { it.first }.sortedBy { it.first == Screen.Settings.route }
    val routes = pages.map { it.first }.filterNot { it == Screen.Settings.route }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // The list holds on to what it was showing, so a row moved past the top would leave the screen.
    fun move(route: String, index: Int, step: Int) {
        AluvioMenu.save(context, movedMenu(layout, routes, route, step))
        scope.launch { list.animateScrollToItem((index + step - 1).coerceAtLeast(0)) }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)) {
        SettingsDetailHeader(stringResource(R.string.menu_settings_title), stringResource(R.string.menu_settings_subtitle))
        // Keyed rows keep the focus on the button that moved.
        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(pages, key = { _, page -> page.first }) { index, (route, label) ->
                val fixed = route == Screen.Settings.route
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md),
                ) {
                    Text(
                        label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                        color = if (route in layout.hidden && !fixed) NuvioTheme.colors.TextSecondary else NuvioTheme.colors.TextPrimary,
                    )
                    if (fixed) {
                        Text(
                            stringResource(R.string.menu_settings_always),
                            style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextSecondary,
                        )
                        return@Row
                    }
                    // At the edges the arrow only dims: a disabled button would drop the focus mid-move.
                    IconButton(
                        onClick = { move(route, index, -1) },
                        modifier = Modifier.alpha(if (index > 0) 1f else 0.3f)
                            .then(if (index == 0 && initialFocusRequester != null) Modifier.focusRequester(initialFocusRequester) else Modifier),
                    ) { Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.menu_settings_up, label)) }
                    IconButton(
                        onClick = { move(route, index, 1) },
                        modifier = Modifier.alpha(if (index < routes.lastIndex) 1f else 0.3f),
                    ) { Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.menu_settings_down, label)) }
                    val shown = route !in layout.hidden
                    var focused by remember { mutableStateOf(false) }
                    Switch(
                        checked = shown,
                        onCheckedChange = { on ->
                            val hidden = if (on) layout.hidden - route else layout.hidden + route
                            AluvioMenu.save(context, layout.copy(hidden = hidden))
                        },
                        modifier = Modifier
                            .onFocusChanged { focused = it.isFocused }
                            .border(2.dp, if (focused) NuvioTheme.colors.FocusRing else Color.Transparent, CircleShape)
                            .padding(4.dp)
                            .semantics { contentDescription = label },
                    )
                }
            }
            item {
                SettingsActionRow(
                    title = stringResource(R.string.menu_settings_reset), subtitle = null,
                    onClick = { AluvioMenu.save(context, AluvioMenuLayout()) },
                )
            }
        }
    }
}
