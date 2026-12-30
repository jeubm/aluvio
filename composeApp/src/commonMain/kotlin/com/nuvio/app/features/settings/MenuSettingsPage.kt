package com.nuvio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.MenuLayout
import com.nuvio.app.MenuPage
import com.nuvio.app.MenuPlace
import com.nuvio.app.MenuSettings
import com.nuvio.app.core.ui.NuvioDragHandle
import com.nuvio.app.core.ui.NuvioReorderableItem
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.drawable
import com.nuvio.app.label
import com.nuvio.app.vector
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Bar / More / Off for each page, and drag to change the order. */
internal fun LazyListScope.menuSettingsContent(isTablet: Boolean) {
    item(key = "menu-header") {
        val tokens = MaterialTheme.nuvio
        SettingsSection(
            title = stringResource(Res.string.menu_pages),
            isTablet = isTablet,
            actions = {
                Text(
                    text = stringResource(Res.string.menu_reset),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.colors.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { MenuSettings.save(MenuLayout.Default) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            },
        ) {
            Text(
                text = stringResource(Res.string.menu_hint, MenuLayout.MAX_SLOTS),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textMuted,
                modifier = Modifier.padding(4.dp),
            )
        }
    }
    val pages = MenuSettings.layout().order.filter { it in MenuSettings.availablePages }
    itemsIndexed(pages, key = { _, page -> MenuSettings.rowKey(page) }) { index, page ->
        MenuRow(page, isFirst = index == 0, isLast = index == pages.lastIndex, isTablet = isTablet)
    }
}

@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.MenuRow(
    page: MenuPage,
    isFirst: Boolean,
    isLast: Boolean,
    isTablet: Boolean,
) {
    val tokens = MaterialTheme.nuvio
    val layout = MenuSettings.layout()
    val place = layout.place(page)
    val color = if (place == MenuPlace.Off) tokens.colors.textMuted else tokens.colors.textPrimary
    val labels = MenuPage.entries.associateWith { it.label() }
    val movedPrefix = stringResource(Res.string.menu_moved)
    fun put(target: MenuPlace) {
        val (next, moved) = layout.withPlace(page, target, MenuSettings.availablePages)
        MenuSettings.save(next)
        if (moved.isNotEmpty()) {
            NuvioToastController.show("$movedPrefix: ${moved.joinToString { labels.getValue(it) }}")
        }
    }
    NuvioReorderableItem(
        key = MenuSettings.rowKey(page),
        enabled = page != MenuPage.Home,
    ) { handle, dragging ->
        Column(modifier = Modifier.settingsCardSegment(isFirst = isFirst, isLast = isLast, isLifted = dragging)) {
            if (!isFirst) SettingsGroupDivider(isTablet = isTablet)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(start = if (isTablet) 20.dp else 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val painter = page.drawable
                val tint = if (place == MenuPlace.Off) tokens.colors.textMuted else tokens.colors.accent
                if (painter != null) {
                    Icon(painterResource(painter), null, tint = tint, modifier = Modifier.size(22.dp))
                } else {
                    Icon(page.vector!!, null, tint = tint, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = page.label(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!page.fixed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        PlaceChip(stringResource(Res.string.menu_bar), place == MenuPlace.Bar) { put(MenuPlace.Bar) }
                        PlaceChip(stringResource(Res.string.menu_more), place == MenuPlace.More) { put(MenuPlace.More) }
                        PlaceChip(stringResource(Res.string.menu_off), place == MenuPlace.Off) { put(MenuPlace.Off) }
                    }
                }
                if (page != MenuPage.Home && handle != null) {
                    with(handle) {
                        NuvioDragHandle(
                            contentDescription = stringResource(Res.string.menu_drag),
                            tint = tokens.colors.textMuted,
                        )
                    }
                } else {
                    Spacer(Modifier.width(48.dp))
                }
            }
        }
    }
}

@Composable
private fun PlaceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val tokens = MaterialTheme.nuvio
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 32.dp)
            .clip(shape)
            .then(
                if (selected) Modifier.background(tokens.colors.accent, shape)
                else Modifier.border(1.dp, tokens.colors.borderDefault, shape),
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary,
            maxLines = 1,
        )
    }
}
