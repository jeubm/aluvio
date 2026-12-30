package com.nuvio.app.features.party.salas

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import com.nuvio.app.features.party.PartyMedia
import androidx.compose.runtime.compositionLocalOf
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.profiles.AvatarRepository
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.sala_added
import nuvio.composeapp.generated.resources.sala_error_add
import nuvio.composeapp.generated.resources.sala_error_connect
import org.jetbrains.compose.resources.getString

/** What the open detail page would add to a room. */
data class SalaCandidate(val media: SalaMedia, val title: String, val meta: SalaMeta? = null)

internal val LocalSalaCandidate = compositionLocalOf<SalaCandidate?> { null }

internal fun salaCandidate(
    type: String,
    id: String,
    name: String,
    season: Int?,
    episode: Int?,
    poster: String? = null,
    background: String? = null,
    logo: String? = null,
): SalaCandidate? {
    val contentId = "$type:$id"
    val meta = PartyMedia(
        type = type, metaId = id, metaType = type, title = name,
        poster = poster, background = background, logo = logo,
    ).toSalaMeta()
    return when {
        type == "movie" -> SalaCandidate(SalaMedia("movie", "stremio", contentId), name, meta)
        season != null && episode != null -> SalaCandidate(
            SalaMedia("episode", "stremio", contentId, season, episode),
            "$name · T$season E$episode",
            meta,
        )
        else -> null
    }
}

private val YOUTUBE_LINK = Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:[^#\\s]*&)?v=|shorts/|live/))([A-Za-z0-9_-]{11})")

internal fun youtubeIdOf(link: String): String? = YOUTUBE_LINK.find(link)?.groupValues?.get(1)

internal suspend fun salaUserAvatar(): String? = ProfileRepository.state.value.activeProfile
    ?.let { AvatarRepository.shareableImageUrl(it) }
    ?.takeIf { it.startsWith("https://") && it.length <= 300 && '?' !in it }

internal fun salaUserName(): String = ProfileRepository.state.value.activeProfile?.name
    // The server refuses long names and control characters.
    ?.filterNot { it.isISOControl() }?.trim()?.take(40)?.trim()?.takeIf { it.isNotEmpty() } ?: "Aluvio"

object SalaActions {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _openRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openRequests = _openRequests.asSharedFlow()

    /** What a room is being created for; the room screen shows it meanwhile. */
    var pending by mutableStateOf<SalaCandidate?>(null)
        private set

    private val _playerClosed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** The viewer backed out of the small player: the app drops the screens that led to it. */
    val playerClosed = _playerClosed.asSharedFlow()

    fun closedPlayer() {
        _playerClosed.tryEmit(Unit)
    }

    /** Adds to the current room, or opens one right away and creates it there. */
    fun addFromDetail(candidate: SalaCandidate) {
        if (pending != null) return
        val creating = SalaSession.state.value.room == null
        if (creating) {
            pending = candidate
            _openRequests.tryEmit(Unit)
        }
        scope.launch {
            try {
                if (creating) SalaSession.create(salaUserName(), salaUserAvatar())
                val error = SalaSession.enqueue(candidate.media, candidate.title.take(120), meta = candidate.meta)
                // A new room has nothing playing yet, so the first item goes straight in.
                if (error == null && creating) SalaSession.next()
                if (error != null) {
                    NuvioToastController.show(getString(Res.string.sala_error_add))
                } else if (!creating) {
                    NuvioToastController.show(getString(Res.string.sala_added))
                }
            } catch (_: SalaException) {
                NuvioToastController.show(getString(Res.string.sala_error_connect))
            } finally {
                pending = null
            }
        }
    }
}
