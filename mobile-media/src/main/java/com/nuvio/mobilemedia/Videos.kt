/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV-Mobile
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia

import androidx.compose.material.icons.Icons
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Schedule
import com.nuvio.mobilemedia.music.MusicRuntime
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.nuvio.mobilemedia.music.*
import com.nuvio.mobilemedia.youtube.*
import kotlinx.coroutines.*

import androidx.compose.foundation.lazy.grid.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem

typealias SaveClip = (String, String, String, String) -> Unit
typealias Download = (String, String, String) -> Unit

internal fun videoCard(id: String, title: String, author: String?, poster: String? = null) =
    YtItem(YtKind.VIDEO, id, title, author, thumbnail = poster, badge = null,
        isLive = false, channelId = null, percentWatched = 0, source = YouTubeMediaItem.fromIds(id, null))

@Composable
internal fun Videos(owner: PanelOwner, accounts: YouTubeAccountViewModel, download: Download?, save: SaveClip?, resume: String?, ui: MediaUi) {
    val app = LocalContext.current.applicationContext
    val feed = viewModel<YouTubeViewModel>(viewModelStoreOwner = owner) { YouTubeViewModel(app) }
    val details = viewModel<YouTubePlayerViewModel>(viewModelStoreOwner = owner) { YouTubePlayerViewModel(app) }
    val state by feed.state.collectAsState()
    val account by accounts.state.collectAsState()
    val channels = remember(feed, account.accounts) { FeedChannels(feed::feedChannel) }
    val subscriptions = remember(state.subs) {
        state.subs?.channels.orEmpty().mapNotNull { channel ->
            val id = channel.channelId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val image = channel.thumbnail?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            id to FeedChannel(id, channel.title, image)
        }.toMap()
    }
    val error by feed.error.collectAsState()
    val resolving by feed.resolving.collectAsState()
    val menu by feed.menu.collectAsState()
    val suggestions by feed.suggestions.collectAsState()
    val focus = LocalFocusManager.current
    // Account and Settings open from the page heading.
    var panel by ui::panel
    var playing by remember { mutableStateOf<YtPlayable?>(null) }
    var docked by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    // Coming back to the tab: retry a feed that leaving interrupted.
    LaunchedEffect(feed) {
        if (ui.previousAccounts != null && (feed.error.value != null || feed.state.value.loading)) {
            feed.selectTab(feed.state.value.tab)
        }
    }
    LaunchedEffect(account.checked, account.accounts) {
        if (account.checked) {
            if (ui.previousAccounts != null && ui.previousAccounts != account.accounts) {
                feed.closeMenu()
                feed.selectTab(state.tab)
            }
            ui.previousAccounts = account.accounts
        }
    }
    fun play(video: YtPlayable) {
        MobileMedia.beforeMusic()
        MobileMedia.pause()
        save?.invoke("history", video.videoId, video.title, "")
        MusicBarLink.videoLeaving = false
        playing = video
        docked = false
    }
    fun choose(it: YtItem, items: List<YtItem>) {
        feed.activate(it, items, ::play)
    }
    fun search(text: String) {
        query = text.trim()
        searching = false
        focus.clearFocus()
        if (query.isNotEmpty()) feed.search(query)
    }
    val requested by com.nuvio.mobilemedia.GroupWatch.open.collectAsState()
    LaunchedEffect(feed, requested) {
        val id = requested ?: return@LaunchedEffect
        com.nuvio.mobilemedia.GroupWatch.open.value = null
        val card = videoCard(id, "YouTube", null)
        choose(card, listOf(card))
    }
    LaunchedEffect(feed, resume) {
        if (resume != null) {
            val card = videoCard(resume, "YouTube", null)
            choose(card, listOf(card))
        }
    }
    val feedScroll = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    // The tab picked in the page's tab row.
    LaunchedEffect(ui.videoTab) {
        val tab = ui.videoTab ?: return@LaunchedEffect
        searching = false
        query = ""
        if (tab != state.tab || (feed.canGoBack && tab != ui.appliedVideoTab)) feed.selectTab(tab)
        ui.appliedVideoTab = tab
    }
    val video = playing
    val context = LocalContext.current
    fun closeVideo() {
        playing = null
        docked = false
        WatchScreen.reset(context)
    }
    // One player at a time: an open video hides the music bar, and starting music closes a shrunk video.
    val music by MusicRuntime.live.collectAsState()
    val musicState = music?.musicPlayer?.state?.collectAsState()
    val musicPlaying = musicState?.value?.isPlaying == true
    SideEffect {
        MusicBarLink.videoOpen = video != null
        if (video == null) MusicBarLink.videoLeaving = false
    }
    DisposableEffect(Unit) { onDispose { MusicBarLink.videoOpen = false; MusicBarLink.videoLeaving = false } }
    // Leaving NuTube puts the app's own screen turn back.
    DisposableEffect(Unit) { onDispose { WatchScreen.reset(context) } }
    // The page heading and tabs step aside while a video plays (not while it's shrunk to the bar).
    SideEffect { ui.watching = video != null && !docked }

    // The browsing part: feeds, search, panels. Stays on screen while a video is shrunk to the bar.
    @Composable fun FeedPage() {
        BackHandler(panel.isNotEmpty() || feed.canGoBack || searching || ui.searchOpen) {
            when {
                panel.isNotEmpty() -> panel = ""
                searching -> searching = false
                ui.searchOpen && !feed.canGoBack -> { ui.searchOpen = false; query = "" }
                else -> {
                    feed.back()
                    // Back at the tab's own page: the search is over, so its box goes too.
                    if (!feed.canGoBack) { ui.searchOpen = false; query = "" }
                }
            }
        }
        if (YouTubeSettings.showClock(app) && LocalConfiguration.current.screenWidthDp >= 600) {
            AndroidClock()
        }
        when (panel) {
            "Account" -> Accounts(accounts, "YouTube")
            "Settings" -> VideoOptions(feed)
            else -> {
                // The search box shows once the heading's Search is pressed (or while a search is shown).
                if (ui.searchOpen || query.isNotEmpty()) {
                    SearchBox(query, androidx.compose.ui.res.stringResource(R.string.mx_search_youtube), { query = it; searching = true; feed.suggest(it) }) { search(query) }
                }
                if (searching) Strip { suggestions.forEach { Choice(it) { search(it) } } }
                if (resolving != null || state.loading || state.loadingMore) LinearProgressIndicator(Modifier.fillMaxWidth())
                val compact = LocalConfiguration.current.screenWidthDp < 600
                val previews = YouTubeSettings.videoPreviews(app) && menu == null && !searching && resolving == null
                if (feed.canGoBack) Choice("Back") { feed.back() }
                state.subTitle?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                // YouTube's filter chips over search results; picking one swaps the results in place.
                state.search?.let { search ->
                    Strip {
                        com.nuvio.mobilemedia.youtube.YtSearchFilter.entries.filterNot { it == com.nuvio.mobilemedia.youtube.YtSearchFilter.SHORTS && YouTubeSettings.hideShorts(app) }.forEach { filter ->
                            Choice(androidx.compose.ui.res.stringResource(filter.labelRes), search.filter == filter) {
                                feed.setSearchFilter(filter)
                            }
                        }
                    }
                }
                (error ?: state.error)?.let { Text(it) }
                if (!account.signedIn && state.tab.needsSignIn) Choice("Sign in") { panel = "Account" }
                if (state.tab == YtTab.HOME && state.subTitle == null) Strip {
                    YouTubeSettings.pinnedPlaylists(app).forEach { (id, title) ->
                        Choice(title) { feed.openPlaylistById(id, title) }
                    }
                }
                CompositionLocalProvider(
                    LocalVideoMenu provides feed::openMenu,
                    LocalFeedChannels provides channels,
                    LocalFeedSubscriptions provides subscriptions,
                ) {
                    feedScroll.SaveableStateProvider("feed:${state.tab.name}:${state.subTitle.orEmpty()}:${state.search?.filter?.name.orEmpty()}") {
                        when {
                            state.isEmpty && !state.loading && state.error == null ->
                                Text(androidx.compose.ui.res.stringResource(R.string.touch_youtube_empty_nothing))
                            // Subscriptions like the YouTube app: your channels along the top, then their videos.
                            state.tab == YtTab.SUBSCRIPTIONS && state.subTitle == null && state.search == null && state.subs != null ->
                                SubscriptionsFeed(state, feed, previews, feed::feedPreview, ::choose)
                            state.grid.isNotEmpty() && compact -> FeedGrid(
                                state, previews, feed::feedPreview, { choose(it, state.grid) }, feed::loadMore)
                            state.grid.isNotEmpty() -> FeedGridClassic(
                                state, { choose(it, state.grid) }, feed::loadMore)
                            compact -> FeedRows(state, previews, feed::feedPreview, ::choose, feed::loadMoreRow)
                            else -> FeedRowsClassic(state, ::choose, feed::loadMoreRow)
                        }
                    }
                }
            }
        }
        menu?.let { m ->
            val item = m.item
            var name by remember(item) { mutableStateOf("") }
            var deleting by remember(item) { mutableStateOf(false) }
            val shape = RoundedCornerShape(28.dp)
            Dialog(onDismissRequest = feed::closeMenu) {
                Surface(Modifier.fillMaxWidth().appPanel(shape), shape, Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp)) {
                        Row(Modifier.padding(4.dp, 2.dp, 4.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            item.videoId?.let { id ->
                                AsyncImage("https://i.ytimg.com/vi/$id/mqdefault.jpg", null,
                                    Modifier.padding(end = 12.dp).size(86.dp, 50.dp).clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                item.author?.trim()?.trimEnd('•', ' ')?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
                            }
                        }
                        if (m.busy || m.loadingPlaylists || m.loadingChannel) LinearProgressIndicator()
                        m.message?.let { Text(it) }
                        item.videoId?.takeIf { item.kind == YtKind.VIDEO }?.let { id ->
                            if (!item.isLive && YouTubeSettings.videoPreviews(app)) MutedPreview(item, feed)
                            ClipActions(id, item.title, item.author.orEmpty(), item.isLive, save, download, feed::closeMenu)
                            GroupWatch.share?.let { share ->
                                val inRoom by GroupWatch.inRoom.collectAsState()
                                val thumbnail = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                                PanelRow(Icons.Rounded.PlaylistAdd, stringResource(if (inRoom) R.string.room_add else R.string.room_watch_together)) {
                                    feed.closeMenu(); share(id, item.title, thumbnail, false, null)
                                }
                                if (inRoom) PanelRow(Icons.Rounded.PlayArrow, stringResource(R.string.room_play_now)) {
                                    feed.closeMenu(); share(id, item.title, thumbnail, true, null)
                                }
                            }
                        }
                        item.channelId?.let { id ->
                            PanelRow(Icons.Rounded.Person, stringResource(R.string.media_view_channel)) { feed.closeMenu(); feed.openChannel(id, item.author ?: item.title) }
                            if (m.subscribed != null) PanelRow(Icons.Rounded.Notifications, stringResource(if (m.subscribed) R.string.media_unsubscribe else R.string.media_subscribe)) { feed.menuToggleSubscribe() }
                            PanelRow(Icons.Rounded.VisibilityOff, stringResource(R.string.media_hide_channel)) { feed.menuBlockChannel() }
                        }
                        if (item.kind == YtKind.PLAYLIST) {
                            PanelRow(Icons.Rounded.PushPin, stringResource(if (m.pinned) R.string.media_unpin else R.string.media_pin_playlist)) { feed.menuTogglePinned() }
                            if (m.signedIn) PanelRow(Icons.Rounded.Delete, stringResource(if (deleting) R.string.media_confirm_delete else R.string.media_delete_playlist)) {
                                if (deleting) feed.menuDeletePlaylist() else deleting = true
                            }
                        }
                        if (m.signedIn) {
                            PanelRow(Icons.Rounded.Block, stringResource(R.string.media_not_interested)) { feed.menuNotInterested() }
                            m.playlists?.forEach { row -> PanelRow(if (row.contains) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline, row.title) { feed.menuTogglePlaylist(row) } }
                            if (m.playlists != null) SearchBox(name, "New playlist", { name = it }, "Create") {
                                if (name.isNotBlank()) { feed.menuCreatePlaylist(name.trim()); name = "" }
                            }
                        }
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (video == null || docked) Column(Modifier.weight(1f)) { FeedPage() }
        if (video != null) Watch(video, feed, details, ::play, download, save, docked = docked, leaving = musicPlaying && docked,
            dock = { if (video.isShorts && !video.isLive) closeVideo() else docked = true },
            expand = { docked = false }, close = ::closeVideo)
    }
}

@Composable
internal fun ClipActions(id: String, title: String, channel: String, live: Boolean, save: SaveClip?, download: Download?,
                         close: () -> Unit) {
    // The app's confirmation shows under this menu, so the menu closes first.
    if (save != null || download != null) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
        if (!live && download != null) PanelTile(Icons.Rounded.Download, stringResource(R.string.media_download)) { close(); download(id, title, channel) }
        if (save != null) PanelTile(Icons.Rounded.BookmarkBorder, stringResource(R.string.media_save)) { close(); save("saved", id, title, channel) }
        if (save != null) PanelTile(Icons.Rounded.Schedule, stringResource(R.string.media_watch_later)) { close(); save("later", id, title, channel) }
    }
}

@Composable
private fun RowScope.PanelTile(icon: ImageVector, label: String, action: () -> Unit) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f))
        .clickable(onClick = action).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null)
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun PanelRow(icon: ImageVector, label: String, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = action).padding(12.dp, 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.padding(end = 14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun SearchBox(value: String, label: String, update: (String) -> Unit,
                       button: String = "Search", run: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(value, update, Modifier.weight(1f), label = { Text(label) }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { run() }))
        TextButton(onClick = run) { Text(button) }
    }
}

/** A profile-specific, local-only read. Opening Home does not attach MediaServiceCore. */
@Composable
fun ContinueVideos(profile: Int, select: @Composable (String, () -> Unit) -> Unit) = key(profile) {
    val app = LocalContext.current.applicationContext
    var selected by remember { mutableStateOf<String?>(null) }
    val revision by YouTubeSettings.homeRowChanges.collectAsState()
    val rows by produceState(emptyList<YouTubeHistoryItem>(), profile, revision, selected) {
        value = withContext(Dispatchers.IO) {
            if (YouTubeSettings.homeEnabled(app, profile)) YouTubeProgress.unfinished(app, profile)
            else emptyList()
        }
    }
    // Home's NuTube row: thumbnails with time left and a progress line, like the main Continue Watching row.
    if (rows.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.nutube_cw_title), style = MaterialTheme.typography.titleLarge,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text("YouTube", Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 2.dp),
                color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(rows, key = { it.videoId }) { item ->
                val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                Column(Modifier.width(200.dp).clip(shape).clickable { selected = item.videoId },
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(Modifier.size(200.dp, 112.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        AsyncImage(item.posterOrStill, null, Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        val left = ((item.durationMs - item.positionMs) / 60_000L).toInt()
                        if (item.durationMs > 0 && left > 0) Text(
                            stringResource(R.string.nutube_cw_left, left),
                            Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 9.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .8f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                            color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall,
                        )
                        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp)
                            .background(androidx.compose.ui.graphics.Color.White.copy(alpha = .25f))) {
                            Box(Modifier.fillMaxWidth(item.percent.coerceIn(0, 100) / 100f).fillMaxHeight()
                                .background(MaterialTheme.colorScheme.primary))
                        }
                    }
                    Text(item.title, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    item.channel?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    selected?.let { select(it) { selected = null } }
}
