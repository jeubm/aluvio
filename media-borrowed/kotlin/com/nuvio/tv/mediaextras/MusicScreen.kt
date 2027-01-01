/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.tv.mediaextras

import com.nuvio.tv.R
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.tv.material3.Text
import com.nuvio.tv.livetv.ui.LiveDialog
import com.nuvio.tv.livetv.ui.LiveTextField
import com.nuvio.tv.livetv.ui.TextInputDialog
import com.nuvio.tv.ui.screens.settings.SettingsActionRow
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.*

private data class LibraryPage(val title: String, val kind: String, val id: String = "")
private data class MusicListing(val pages: List<LibraryPage> = emptyList(), val tracks: List<Song> = emptyList())

private fun MusicSession.browse(page: LibraryPage): MusicListing = when (page.kind) {
    "server" -> {
        val offset = page.id.toIntOrNull() ?: 0
        val server = navidrome()
        val albums = server.albums(offset).getOrThrow()
        MusicListing(buildList {
            if (offset == 0) add(LibraryPage("Server playlists", "playlists"))
            albums.forEach { add(LibraryPage(it.name + "  ·  " + it.artist, "album", it.id)) }
            if (albums.size == 60) add(LibraryPage("More albums", "server", (offset + 60).toString()))
        })
    }
    "playlists" -> MusicListing(navidrome().playlists().getOrThrow().map { LibraryPage(it.name, "playlist", it.id) })
    "playlist" -> MusicListing(tracks = navidrome().playlist(page.id).getOrThrow().songs)
    "album" -> MusicListing(tracks = navidrome().album(page.id).getOrThrow().songs)
    "dav" -> {
        val entries = directory(page.id)
        MusicListing(
            entries.filter { it.isDirectory }.map { LibraryPage(it.name, "dav", relativePath(it.url).trimEnd('/') + "/") },
            entries.filterNot { it.isDirectory }.map {
                val id = "webdav:" + relativePath(it.url)
                Song(id, it.name, "WebDAV", localUri = id)
            }
        )
    }
    else -> MusicListing()
}

@Composable
internal fun MusicScreen(session: MusicSession) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    var history by remember { mutableStateOf(emptyList<LibraryPage>()) }
    val current = history.lastOrNull()
    var listing by remember { mutableStateOf(MusicListing()) }
    var message by remember { mutableStateOf("") }
    var server by remember { mutableStateOf<Boolean?>(null) }
    var song by remember { mutableStateOf<Song?>(null) }
    var saveAs by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    var search by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    fun open(page: LibraryPage) { history = history + page }
    fun back() { history = history.dropLast(1) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) open(LibraryPage(context.getString(R.string.pm_on_tv_usb), "device"))
        else message = context.getString(R.string.pm_denied)
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val tracks = uris.map { uri ->
                runCatching { app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                Song("local:$uri", uri.lastPathSegment?.substringAfterLast('/') ?: "Audio", context.getString(R.string.pm_selected), localUri = uri.toString())
            }
            session.play(tracks)
        }
    }
    LaunchedEffect(session) { session.load() }
    LaunchedEffect(current, refresh) {
        filter = ""
        listing = MusicListing()
        message = ""
        if (current == null || current.kind in setOf("queue", "saved")) return@LaunchedEffect
        message = context.getString(R.string.pm_loading)
        try {
            listing = withContext(Dispatchers.IO) {
                if (current.kind == "device") MusicListing(tracks = LocalMusicRepository.scan(app))
                else session.browse(current)
            }
            message = if (listing == MusicListing()) context.getString(R.string.pm_empty) else ""
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { message = context.getString(R.string.pm_load_failed) }
    }
    val tracks = when (current?.kind) {
        "saved" -> session.collections[current.title].orEmpty()
        "queue" -> session.queue
        else -> listing.tracks
    }
    val shown = remember(tracks, filter) {
        if (filter.isBlank()) tracks else tracks.filter { it.title.contains(filter, true) || it.artist.contains(filter, true) }
    }
    BackHandler(enabled = current != null) { back() }
    val playing = session.song
    MediaPage(
        current?.title ?: context.getString(R.string.pm_music),
        when {
            session.failed -> context.getString(R.string.pm_play_failed)
            playing != null -> (if (session.playing) context.getString(R.string.pm_playing) + "  ·  " else context.getString(R.string.pm_paused) + "  ·  ") + playing.title + "  •  " + playing.artist
            else -> context.getString(R.string.pm_library)
        },
        current,
        { first ->
            if (current != null) MediaButton(context.getString(R.string.pm_back), first) { back() }
            else MediaButton(context.getString(R.string.pm_on_tv), first) {
                if (LocalMusicRepository.hasPermission(context)) open(LibraryPage(context.getString(R.string.pm_on_tv_usb), "device"))
                else permission.launch(LocalMusicRepository.requiredPermission())
            }
            if (playing != null) {
                MediaButton(context.getString(R.string.pm_previous)) { session.previous() }
                MediaButton(if (session.playing) context.getString(R.string.pm_pause) else context.getString(R.string.pm_play)) { session.toggle() }
                MediaButton(context.getString(R.string.pm_next)) { session.next() }
                if (current?.kind != "queue") MediaButton(context.getString(R.string.pm_queue)) { open(LibraryPage(context.getString(R.string.pm_up_next), "queue")) }
            } else if (current == null) MediaButton(context.getString(R.string.pm_choose)) {
                runCatching { pick.launch(arrayOf("audio/*")) }.onFailure { message = context.getString(R.string.pm_no_picker) }
            }
            if (tracks.isNotEmpty()) MediaButton(context.getString(R.string.pm_find)) { search = true }
        }
    ) {
        if (message.isNotEmpty()) note(message)
        if (!session.ready) note(context.getString(R.string.pm_opening))
        else if (current == null) {
            if (session.hasNavi) choice("Navidrome", context.getString(R.string.pm_navi_sub)) { open(LibraryPage("Navidrome", "server")) }
            if (session.hasWeb) choice("WebDAV", context.getString(R.string.pm_dav_sub)) { open(LibraryPage("WebDAV", "dav")) }
            session.collections.forEach { (name, songs) ->
                choice(if (name == "Favorites") context.getString(R.string.pm_favorites) else name, context.getString(R.string.pm_tracks, songs.size)) { open(LibraryPage(name, "saved")) }
            }
            choice(if (session.hasNavi) context.getString(R.string.pm_navi_manage) else context.getString(R.string.pm_navi_connect), context.getString(R.string.pm_navi_hint)) { server = false }
            choice(if (session.hasWeb) context.getString(R.string.pm_dav_manage) else context.getString(R.string.pm_dav_connect), context.getString(R.string.pm_dav_hint)) { server = true }
            if (playing != null) choice(context.getString(R.string.pm_stop)) { session.resetPlayer() }
        } else {
            if (current.kind == "queue" && shown.isNotEmpty()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MediaButton(if (session.shuffle) context.getString(R.string.pm_shuffle_on) else context.getString(R.string.pm_shuffle_off)) { session.toggleShuffle() }
                        MediaButton(when (session.repeat) {
                            Player.REPEAT_MODE_ALL -> context.getString(R.string.pm_repeat_all)
                            Player.REPEAT_MODE_ONE -> context.getString(R.string.pm_repeat_one)
                            else -> context.getString(R.string.pm_repeat_off)
                        }) { session.cycleRepeat() }
                        MediaButton("−10 s") { session.seek(-10_000) }
                        MediaButton("+10 s") { session.seek(10_000) }
                        MediaButton(context.getString(R.string.pm_save_list)) { saveAs = true }
                    }
                }
            }
            if (filter.isNotBlank()) choice(context.getString(R.string.pm_clear_search), filter) { filter = "" }
            listing.pages.forEach { page ->
                choice(
                    when (page.title) {
                        "Server playlists" -> context.getString(R.string.pm_server_lists)
                        "More albums" -> context.getString(R.string.pm_more_albums)
                        else -> page.title
                    }
                ) { open(page) }
            }
            itemsIndexed(shown) { i, item ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsActionRow(
                        title = item.title, subtitle = listOfNotNull(item.artist, item.albumName, item.durationText).joinToString("  •  "),
                        value = if (playing == item) context.getString(R.string.pm_current) else null,
                        onClick = { session.play(shown, i) }, modifier = Modifier.weight(1f)
                    )
                    MediaButton(context.getString(R.string.pm_options)) { song = item }
                }
            }
            if (current.kind == "saved") choice(context.getString(R.string.pm_remove_list), context.getString(R.string.pm_files_kept)) {
                session.save(current.title, emptyList())
                back()
            }
            if (current.kind !in setOf("saved", "queue")) choice(context.getString(R.string.pm_refresh)) { refresh++ }
        }
    }
    if (saveAs) TextInputDialog(context.getString(R.string.pm_save_list), "", context.getString(R.string.pm_list_name), context.getString(R.string.pm_save), { saveAs = false }, {
        if (it.isNotBlank() && it.trim() !in session.collections) {
            session.save(it.trim(), session.queue)
            saveAs = false
        } else message = context.getString(R.string.pm_new_name)
    })
    if (search) TextInputDialog(context.getString(R.string.pm_find_track), filter, context.getString(R.string.pm_artist_title), context.getString(R.string.pm_find), { search = false }, {
        filter = it.trim()
        search = false
    })
    song?.let { track ->
        val favorites = session.collections["Favorites"].orEmpty()
        val liked = track in favorites
        LiveDialog(onDismiss = { song = null }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(track.title, color = NuvioTheme.colors.TextPrimary)
                MediaButton(context.getString(R.string.pm_add_queue)) { session.enqueue(track); song = null }
                MediaButton(if (liked) context.getString(R.string.pm_unfav) else context.getString(R.string.pm_fav)) {
                    session.save("Favorites", if (liked) favorites - track else favorites + track)
                    song = null
                }
                MediaButton(context.getString(R.string.pm_cancel)) { song = null }
            }
        }
    }
    server?.let { dav ->
        ServerDialog(dav, if (dav) session.hasWeb else session.hasNavi, { server = null }) { url, user, password ->
            server = null
            scope.launch {
                message = context.getString(R.string.pm_checking)
                try {
                    session.configure(dav, url, user, password)
                    message = if (url.isBlank()) context.getString(R.string.pm_disconnected) else context.getString(R.string.pm_connected)
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { message = context.getString(R.string.pm_connect_failed) }
            }
        }
    }
}

@Composable
private fun ServerDialog(dav: Boolean, connected: Boolean, dismiss: () -> Unit, save: (String, String, String) -> Unit) {
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val first = remember { FocusRequester() }
    val context = LocalContext.current
    LiveDialog(onDismiss = dismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (dav) context.getString(R.string.pm_dav_folder) else context.getString(R.string.pm_navi_server), color = NuvioTheme.colors.TextPrimary)
            LiveTextField(url, { url = it }, "https://…", first)
            LiveTextField(username, { username = it }, context.getString(R.string.pm_user))
            LiveTextField(password, { password = it }, context.getString(R.string.pm_password), password = true)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MediaButton(context.getString(R.string.pm_connect)) { if (url.isNotBlank()) save(url, username, password) }
                if (connected) MediaButton(context.getString(R.string.pm_disconnect)) { save("", "", "") }
                MediaButton(context.getString(R.string.pm_cancel), action = dismiss)
            }
        }
    }
    LaunchedEffect(Unit) { withFrameNanos {}; first.requestFocus() }
}
