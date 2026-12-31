package com.nuvio.app.features.party.salas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioInputField
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.party.PartyMedia
import com.nuvio.app.features.search.SearchRepository
import com.nuvio.app.features.servers.ServerCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode

internal data class SalaQueueCandidate(val media: SalaMedia, val title: String, val meta: SalaMeta)

internal fun salaSearchItems(sections: List<HomeCatalogSection>): List<MetaPreview> =
    sections.asSequence()
        .flatMap { it.items.asSequence() }
        .filter { it.type == "movie" || it.type == "series" }
        .distinctBy { "${it.type}:${it.id}" }
        .toList()

internal fun salaSeriesSeasons(meta: MetaDetails): List<Int> =
    meta.videos.mapNotNull { it.season }.distinct().sorted()

internal fun salaSeasonEpisodes(meta: MetaDetails, season: Int): List<MetaVideo> =
    meta.videos
        .filter { it.season == season && it.episode != null }
        .sortedWith(compareBy({ it.episode }, { it.title }))

internal fun salaMovieCandidate(item: MetaPreview): SalaQueueCandidate? {
    if (item.type != "movie") return null
    val party = PartyMedia(
        type = item.type,
        metaId = item.id,
        metaType = item.type,
        videoId = item.id,
        title = item.name,
        description = item.description,
        poster = item.poster,
        background = item.banner,
    )
    return SalaQueueCandidate(
        media = party.toSalaMedia() ?: return null,
        title = item.name.trim().take(120),
        meta = party.toSalaMeta(),
    )
}

internal fun salaEpisodeCandidate(show: MetaDetails, episode: MetaVideo): SalaQueueCandidate? {
    val season = episode.season ?: return null
    val number = episode.episode ?: return null
    val type = show.type.ifBlank { "series" }
    val party = PartyMedia(
        type = type,
        metaId = show.id,
        metaType = type,
        videoId = "${show.id}:$season:$number",
        season = season,
        episode = number,
        title = show.name,
        episodeTitle = episode.title,
        description = show.description,
        poster = show.poster,
        background = show.background,
        logo = show.logo,
    )
    return SalaQueueCandidate(
        media = party.toSalaMedia() ?: return null,
        title = "${show.name} · ${localizedSeasonEpisodeCode(season, number)}".take(120),
        meta = party.toSalaMeta(),
    )
}

private suspend fun <T> searchAttempt(block: suspend () -> T): T? = try {
    block()
} catch (error: CancellationException) {
    throw error
} catch (_: Throwable) {
    null
}

private suspend fun searchSala(query: String): List<MetaPreview> {
    val activeAddons = AddonRepository.uiState.value.addons.enabledAddons().filter { it.manifest != null }
    val requests = SearchRepository.buildSearchRequests(activeAddons, query)
    val serverRefs = ServerCatalog.searchTargets()
    return coroutineScope {
        val addonJobs = requests.map { request ->
            async {
                searchAttempt {
                    with(SearchRepository) { request.toSection(forceRefresh = false) }
                }
            }
        }
        val serverJobs = serverRefs.map { ref ->
            async { searchAttempt { ServerCatalog.searchSection(ref, query) } }
        }
        salaSearchItems((addonJobs + serverJobs).awaitAll().filterNotNull())
    }
}

@Composable
internal fun SalaQueueSearchDialog(onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<MetaPreview>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var show by remember { mutableStateOf<MetaPreview?>(null) }
    val addons by AddonRepository.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val added = stringResource(Res.string.sala_added)
    val addFailed = stringResource(Res.string.sala_error_add)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    LaunchedEffect(Unit) { AddonRepository.initialize() }

    LaunchedEffect(query, addons.addons) {
        val text = query.trim()
        if (text.isEmpty()) {
            loading = false
            results = emptyList()
            searched = false
            failed = false
            return@LaunchedEffect
        }
        delay(350)
        loading = true
        failed = false
        searched = false
        try {
            results = withContext(Dispatchers.Default) { searchSala(text) }
            searched = true
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            results = emptyList()
            failed = true
            searched = true
        } finally {
            loading = false
        }
    }

    val currentShow = show
    DialogSurface(
        onDismissRequest = onDismiss,
        title = currentShow?.name ?: stringResource(Res.string.sala_search_title),
    ) {
        if (currentShow == null) {
            NuvioInputField(
                value = query,
                onValueChange = { query = it.take(120) },
                placeholder = stringResource(Res.string.sala_search_placeholder),
            )
            Box(Modifier.fillMaxWidth().height(300.dp)) {
                when {
                    loading -> NuvioLoadingIndicator(Modifier.align(Alignment.Center))
                    failed -> Text(
                        stringResource(Res.string.sala_search_failed),
                        Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.error,
                    )
                    searched && results.isEmpty() -> Text(
                        stringResource(Res.string.sala_search_empty),
                        Modifier.align(Alignment.Center),
                        color = muted,
                    )
                    results.isNotEmpty() -> LazyColumn(Modifier.fillMaxWidth()) {
                        items(results, key = { "${it.type}:${it.id}" }) { item ->
                            SalaSearchResultRow(item) {
                                if (item.type == "series") {
                                    show = item
                                } else {
                                    scope.launch {
                                        val candidate = salaMovieCandidate(item)
                                        if (candidate == null) {
                                            NuvioToastController.show(addFailed)
                                        } else {
                                            val error = SalaSession.enqueue(candidate.media, candidate.title, meta = candidate.meta)
                                            NuvioToastController.show(if (error == null) added else addFailed)
                                            if (error == null) onDismiss()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            DialogButtons {
                DialogButton(
                    text = stringResource(Res.string.sala_cancel),
                    onClick = onDismiss,
                )
            }
        } else {
            SalaSeriesPicker(
                show = currentShow,
                onBack = { show = null },
                onAdded = onDismiss,
                addedMessage = added,
                failedMessage = addFailed,
            )
        }
    }
}

@Composable
private fun SalaSearchResultRow(item: MetaPreview, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val poster = item.poster
        if (poster != null) {
            AsyncImage(
                model = poster,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(44.dp).height(66.dp).clip(RoundedCornerShape(6.dp)),
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(if (item.type == "series") Res.string.media_series else Res.string.media_movies),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SalaSeriesPicker(
    show: MetaPreview,
    onBack: () -> Unit,
    onAdded: () -> Unit,
    addedMessage: String,
    failedMessage: String,
) {
    var meta by remember { mutableStateOf<MetaDetails?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(show.type, show.id) {
        loading = true
        failed = false
        meta = null
        val result = withContext(Dispatchers.Default) {
            try {
                MetaDetailsRepository.fetch(show.type, show.id)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                null
            }
        }
        meta = result
        failed = result == null
        loading = false
    }

    val details = meta
    when {
        loading -> {
            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                NuvioLoadingIndicator()
            }
            DialogButtons {
                DialogButton(text = stringResource(Res.string.sala_back), onClick = onBack)
            }
        }
        failed || details == null -> {
            Text(
                stringResource(Res.string.sala_series_failed),
                Modifier.padding(vertical = 24.dp),
                color = MaterialTheme.colorScheme.error,
            )
            DialogButtons {
                DialogButton(text = stringResource(Res.string.sala_back), onClick = onBack)
            }
        }
        else -> SalaSeriesEpisodes(
            details = details,
            onBack = onBack,
            onAdded = onAdded,
            addedMessage = addedMessage,
            failedMessage = failedMessage,
        )
    }
}

@Composable
private fun SalaSeriesEpisodes(
    details: MetaDetails,
    onBack: () -> Unit,
    onAdded: () -> Unit,
    addedMessage: String,
    failedMessage: String,
) {
    val seasons = remember(details) { salaSeriesSeasons(details) }
    var season by remember(details) { mutableStateOf(seasons.firstOrNull()) }
    val episodes = remember(details, season) { season?.let { salaSeasonEpisodes(details, it).distinctBy { episode -> episode.episode } }.orEmpty() }
    var selected by remember(details, season) { mutableStateOf(setOf<Int>()) }
    var adding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (seasons.isEmpty()) {
        Text(
            stringResource(Res.string.sala_episodes_empty),
            Modifier.padding(vertical = 24.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        DialogButtons {
            DialogButton(text = stringResource(Res.string.sala_back), onClick = onBack)
        }
        return
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(seasons) { value ->
            FilterChip(
                selected = value == season,
                onClick = { if (value != season) season = value },
                label = { Text(stringResource(Res.string.sala_season, value)) },
            )
        }
    }
    if (episodes.isEmpty()) {
        Text(
            stringResource(Res.string.sala_episodes_empty),
            Modifier.padding(vertical = 16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        LazyColumn(Modifier.fillMaxWidth().height(260.dp)) {
            items(episodes, key = { "${it.season}:${it.episode}" }) { episode ->
                val number = episode.episode ?: 0
                val checked = number in selected
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(enabled = !adding) {
                            selected = if (checked) selected - number else selected + number
                        }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = checked,
                        enabled = !adding,
                        onCheckedChange = { mark ->
                            selected = if (mark) selected + number else selected - number
                        },
                    )
                    Text("E$number", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text(episode.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
        }
    }
    DialogButtons {
        DialogButton(
            text = stringResource(Res.string.sala_back),
            onClick = onBack,
            enabled = !adding,
        )
        DialogButton(
            text = stringResource(Res.string.sala_add_selected, selected.size),
            onClick = {
                val chosen = episodes.filter { it.episode in selected }
                val candidates = chosen.mapNotNull { salaEpisodeCandidate(details, it) }
                if (candidates.isEmpty()) {
                    NuvioToastController.show(failedMessage)
                    return@DialogButton
                }
                adding = true
                scope.launch {
                    var added = 0
                    for (candidate in candidates) {
                        if (SalaSession.enqueue(candidate.media, candidate.title, meta = candidate.meta) == null) added++
                    }
                    adding = false
                    NuvioToastController.show(if (added > 0) addedMessage else failedMessage)
                    if (added > 0) onAdded()
                }
            },
            style = DialogButtonStyle.Primary,
            enabled = selected.isNotEmpty(),
            loading = adding,
        )
    }
}
