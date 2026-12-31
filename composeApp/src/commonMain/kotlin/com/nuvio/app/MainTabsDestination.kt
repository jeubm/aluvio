package com.nuvio.app

import androidx.compose.runtime.DisposableEffect
import com.nuvio.app.features.media.LocalNavBarHazeState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.LocalNuvioBottomNavigationOverlayPadding
import com.nuvio.app.core.ui.LocalNuvioTopNavigationOverlayPadding
import com.nuvio.app.core.ui.LocalNuvioNavBarScrollState
import com.nuvio.app.core.ui.NuvioNavBarScrollState
import com.nuvio.app.core.ui.NuvioClassicNavigationBar
import com.nuvio.app.core.ui.FloatingNavigationBar
import com.nuvio.app.core.ui.FloatingNavigationItem
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.rememberNuvioNavBarScrollState
import com.nuvio.app.features.media.MediaPages
import com.nuvio.app.features.profiles.NuvioProfile
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.profiles.ProfileSwitcherTab
import com.nuvio.app.features.settings.NavBarStyle
import com.nuvio.app.features.settings.ThemeSettingsRepository
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.menu_more
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun MainTabsDestination(
    selectedTab: AppScreenTab,
    initialHomeReady: Boolean,
    rootRouteActive: Boolean,
    useTabletFloatingTabBar: Boolean,
    useNativeNavigation: Boolean,
    useNativeTabBar: Boolean,
    liquidGlassNativeTabBarSupported: Boolean,
    liquidGlassNativeTabBarEnabled: Boolean,
    requests: AppTabRequests,
    state: AppTabState,
    actions: (isTabletLayout: Boolean) -> AppTabActions,
    onBack: () -> Unit,
    onTabSelected: (AppScreenTab) -> Unit,
    onEditMenu: () -> Unit,
    onProfileSelected: (NuvioProfile) -> Unit,
    onAddProfileRequested: () -> Unit,
) {
    PlatformBackHandler(enabled = rootRouteActive, onBack = onBack)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTabletLayout = useTabletFloatingTabBar || maxWidth >= 768.dp
        val tabActions = remember(actions, isTabletLayout) { actions(isTabletLayout) }
        val useNativeBottomTabs = if (useNativeNavigation) {
            useNativeTabBar
        } else {
            liquidGlassNativeTabBarSupported && liquidGlassNativeTabBarEnabled && initialHomeReady
        }
        val tabsRouteActive = rootRouteActive
        val navBarScrollState = rememberNuvioNavBarScrollState()
        val navBarHazeState = rememberHazeState()
        val navBarStyleSetting by remember { ThemeSettingsRepository.navBarStyle }.collectAsStateWithLifecycle()
        val navBarGlowEnabled by ThemeSettingsRepository.navBarGlowEnabled.collectAsStateWithLifecycle()
        var musicBarShown by remember { mutableStateOf(false) }
        var moreOpen by remember { mutableStateOf(false) }
        val menu = MenuSettings.layout()
        val availablePages = MenuSettings.availablePages
        val barPages = menu.pages(MenuPlace.Bar, availablePages)
        val morePages = menu.pages(MenuPlace.More, availablePages)
        val openPage: (MenuPage) -> Unit = { page ->
            val tab = page.tab
            when {
                tab != null -> onTabSelected(tab)
                page == MenuPage.Downloads -> tabActions.onDownloadsClick()
                page == MenuPage.Calendar -> tabActions.onCalendarClick()
            }
        }
        val pageItems = barPages.map { page ->
            val label = page.label()
            val selected = selectedTab == page.tab
            FloatingNavigationItem(
                selected = selected,
                onClick = { openPage(page) },
                // Profile draws its own photo; an icon here would show through it.
                icon = page.vector.takeIf { page != MenuPage.Profile },
                drawable = page.drawable,
                label = label,
                content = if (page != MenuPage.Profile) null else { onClick ->
                    ProfileSwitcherTab(
                        selected = selected,
                        onClick = onClick,
                        onProfileSelected = onProfileSelected,
                        onAddProfileRequested = onAddProfileRequested,
                        // The classic bar is solid: no blur behind the popup, and it opens above.
                        hazeState = navBarHazeState.takeIf { isTabletLayout || navBarStyleSetting != NavBarStyle.CLASSIC },
                        popupBelowAnchor = isTabletLayout,
                    )
                },
            )
        }
        val floatingNavigationItems = if (morePages.isEmpty()) pageItems else {
            val more = FloatingNavigationItem(
                selected = morePages.any { it.tab == selectedTab },
                onClick = { moreOpen = true },
                icon = MoreTabIcon,
                label = stringResource(Res.string.menu_more),
            )
            // Before Profile when Profile closes the bar.
            val at = if (barPages.lastOrNull() == MenuPage.Profile) pageItems.lastIndex else pageItems.size
            pageItems.toMutableList().apply { add(at, more) }
        }
        if (moreOpen) {
            MoreMenuSheet(
                pages = morePages,
                onOpenPage = openPage,
                onEditMenu = onEditMenu,
                onDismiss = { moreOpen = false },
            )
        }

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (initialHomeReady) 1f else 0f),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                if (!isTabletLayout && !useNativeBottomTabs && navBarStyleSetting == NavBarStyle.CLASSIC) {
                    NuvioClassicNavigationBar {
                        floatingNavigationItems.forEach { item ->
                            val content = item.content
                            val drawable = item.drawable
                            when {
                                content != null -> NavItem(selected = item.selected, onClick = item.onClick) {
                                    content(item.onClick)
                                }
                                drawable != null -> NavItem(
                                    selected = item.selected,
                                    onClick = item.onClick,
                                    icon = drawable,
                                    contentDescription = item.label,
                                )
                                else -> NavItem(
                                    selected = item.selected,
                                    onClick = item.onClick,
                                    icon = item.icon!!,
                                    contentDescription = item.label,
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                CompositionLocalProvider(
                    LocalNuvioBottomNavigationOverlayPadding provides (if (useNativeBottomTabs) 49.dp else if (!isTabletLayout && navBarStyleSetting != NavBarStyle.CLASSIC) 72.dp else 0.dp) +
                        if (musicBarShown) 82.dp else 0.dp,
                    LocalNuvioNavBarScrollState provides navBarScrollState,
                    LocalNuvioTopNavigationOverlayPadding provides if (isTabletLayout && !useNativeBottomTabs) 68.dp else 0.dp,
                ) {
                    AppTabHost(
                        selectedTab = selectedTab,
                        requests = requests,
                        state = state,
                        actions = tabActions,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (isTabletLayout || navBarStyleSetting != NavBarStyle.CLASSIC) Modifier.hazeSource(state = navBarHazeState) else Modifier)
                            .then(if (navBarStyleSetting == NavBarStyle.ADAPTIVE) Modifier.nestedScroll(navBarScrollState.nestedScrollConnection) else Modifier)
                            .padding(innerPadding),
                    )
                }

                MediaPages.musicBar?.let { musicBar ->
                    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val above = when {
                        isTabletLayout -> navigationBottom + 8.dp
                        navBarStyleSetting != NavBarStyle.CLASSIC -> navigationBottom + 90.dp
                        else -> innerPadding.calculateBottomPadding() + 8.dp
                    }
                    CompositionLocalProvider(
                        LocalNavBarHazeState provides navBarHazeState.takeIf { isTabletLayout || navBarStyleSetting != NavBarStyle.CLASSIC },
                    ) {
                        val shown = musicBar(
                            state.profileId ?: ProfileRepository.activeProfileId,
                            // As wide as the menu bar; the bar itself adds 8 dp each side.
                            Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp)
                                .widthIn(max = 416.dp).fillMaxWidth().padding(bottom = above),
                        ) { onTabSelected(AppScreenTab.Music) }
                        // Inside this scope: it's the one that recomposes when the bar hides.
                        SideEffect { musicBarShown = shown }
                        DisposableEffect(shown) {
                            MediaPages.musicBarShown = shown
                            onDispose { MediaPages.musicBarShown = false }
                        }
                    }
                }

                if (isTabletLayout && !useNativeBottomTabs) {
                    val tabletNavBarScrollState = remember { NuvioNavBarScrollState().apply { collapse() } }
                    FloatingNavigationBar(
                        modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 416.dp),
                        scrollState = tabletNavBarScrollState,
                        hazeState = navBarHazeState,
                        contentPadding = PaddingValues(
                            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 10.dp,
                            bottom = 8.dp,
                        ),
                        compactSize = true,
                        items = floatingNavigationItems,
                        glowEnabled = navBarGlowEnabled,
                    )
                }

                if (!isTabletLayout && !useNativeBottomTabs && navBarStyleSetting != NavBarStyle.CLASSIC) {
                    when (navBarStyleSetting) {
                        NavBarStyle.EXPANDED -> navBarScrollState.expand()
                        NavBarStyle.COMPACT -> navBarScrollState.collapse()
                        else -> {}
                    }
                    FloatingNavigationBar(
                        modifier = Modifier.align(Alignment.BottomCenter),
                        scrollState = navBarScrollState,
                        hazeState = navBarHazeState,
                        items = floatingNavigationItems,
                        glowEnabled = navBarGlowEnabled,
                    )
                }
            }
        }
    }
}
