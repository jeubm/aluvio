package com.nuvio.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.features.settings.SettingsNavigationRow
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun MenuPage.label(): String = when (this) {
    MenuPage.Home -> stringResource(Res.string.compose_nav_home)
    MenuPage.Search -> stringResource(Res.string.compose_nav_search)
    MenuPage.YouTube -> "YouTube"
    MenuPage.Music -> stringResource(Res.string.compose_nav_music)
    MenuPage.Library -> stringResource(Res.string.compose_nav_library)
    MenuPage.Downloads -> stringResource(Res.string.compose_settings_root_downloads_title)
    MenuPage.Calendar -> stringResource(Res.string.calendar_title)
    MenuPage.Profile -> stringResource(Res.string.compose_nav_profile)
}

/** Search and Library use Nuvio's own drawings instead of [vector]. */
internal val MenuPage.drawable: DrawableResource?
    get() = when (this) {
        MenuPage.Search -> Res.drawable.sidebar_search
        MenuPage.Library -> Res.drawable.sidebar_library
        else -> null
    }

internal val MenuPage.vector: ImageVector?
    get() = when (this) {
        MenuPage.Home -> Icons.Filled.Home
        MenuPage.YouTube -> Icons.Filled.SmartDisplay
        MenuPage.Music -> Icons.Filled.MusicNote
        MenuPage.Downloads -> Icons.Filled.Download
        MenuPage.Calendar -> Icons.Filled.CalendarMonth
        MenuPage.Profile -> Icons.Filled.Person
        MenuPage.Search, MenuPage.Library -> null
    }

internal val MoreTabIcon: ImageVector get() = Icons.Filled.GridView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoreMenuSheet(
    pages: List<MenuPage>,
    onOpenPage: (MenuPage) -> Unit,
    onEditMenu: () -> Unit,
    onDismiss: () -> Unit,
) {
    NuvioModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        pages.forEach { page ->
            SettingsNavigationRow(
                title = page.label(),
                description = null,
                icon = page.vector,
                iconPainter = page.drawable?.let { painterResource(it) },
                isTablet = false,
                onClick = { onDismiss(); onOpenPage(page) },
            )
        }
        SettingsNavigationRow(
            title = stringResource(Res.string.menu_edit),
            description = null,
            icon = Icons.Filled.Edit,
            isTablet = false,
            onClick = { onDismiss(); onEditMenu() },
        )
    }
}
