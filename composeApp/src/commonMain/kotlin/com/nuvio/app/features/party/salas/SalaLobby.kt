package com.nuvio.app.features.party.salas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.party.PARTY_CODE_LENGTH
import com.nuvio.app.features.party.PartyAvatar
import com.nuvio.app.features.party.formatPartyCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.party_title
import nuvio.composeapp.generated.resources.sala_cancel
import nuvio.composeapp.generated.resources.sala_code
import nuvio.composeapp.generated.resources.sala_code_prompt
import nuvio.composeapp.generated.resources.sala_create
import nuvio.composeapp.generated.resources.sala_diary
import nuvio.composeapp.generated.resources.sala_error_banned
import nuvio.composeapp.generated.resources.sala_error_code
import nuvio.composeapp.generated.resources.sala_error_connect
import nuvio.composeapp.generated.resources.sala_error_full
import nuvio.composeapp.generated.resources.sala_error_locked
import nuvio.composeapp.generated.resources.sala_friend_accept
import nuvio.composeapp.generated.resources.sala_friend_asks
import nuvio.composeapp.generated.resources.sala_friend_in_room
import nuvio.composeapp.generated.resources.sala_friend_offline
import nuvio.composeapp.generated.resources.sala_friend_online
import nuvio.composeapp.generated.resources.sala_friends
import nuvio.composeapp.generated.resources.sala_friends_empty
import nuvio.composeapp.generated.resources.sala_join_short
import nuvio.composeapp.generated.resources.sala_new_hint
import nuvio.composeapp.generated.resources.sala_new_title
import nuvio.composeapp.generated.resources.sala_preview_checking
import nuvio.composeapp.generated.resources.sala_preview_failed
import nuvio.composeapp.generated.resources.sala_preview_found
import nuvio.composeapp.generated.resources.sala_preview_host
import nuvio.composeapp.generated.resources.sala_preview_watching
import nuvio.composeapp.generated.resources.sala_own_rooms
import nuvio.composeapp.generated.resources.sala_recent
import nuvio.composeapp.generated.resources.sala_remove
import nuvio.composeapp.generated.resources.sala_tab_create
import nuvio.composeapp.generated.resources.sala_tab_join
import nuvio.composeapp.generated.resources.sala_untitled
import org.jetbrains.compose.resources.stringResource

private enum class LobbyPreview { Loading, Found, Missing, Failed }

/** «Ver en grupo» without a room: join, create and friends, one tab each. */
@Composable
internal fun SalaLobby(initialCode: String) {
    var code by rememberSaveable { mutableStateOf(initialCode) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val failed = stringResource(Res.string.sala_error_connect)
    val notFound = stringResource(Res.string.sala_error_code)
    val banned = stringResource(Res.string.sala_error_banned)
    val locked = stringResource(Res.string.sala_error_locked)
    val full = stringResource(Res.string.sala_error_full)
    fun enter(request: suspend () -> Unit) {
        busy = true
        scope.launch {
            try {
                request()
            } catch (error: SalaException) {
                NuvioToastController.show(
                    when (error.code) {
                        "INVALID_INVITE", "INVALID_INPUT" -> notFound
                        "BANNED" -> banned
                        "LOCKED" -> locked
                        "CAPACITY" -> full
                        else -> failed
                    },
                )
            } finally {
                busy = false
            }
        }
    }
    var recent by remember { mutableStateOf(RecentSalas.list()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val social by SalaFriends.state.collectAsStateWithLifecycle()
    // Friend requests and rooms opened on the TV show up while this screen is open.
    LaunchedEffect(Unit) {
        while (true) {
            SalaFriends.refresh()
            delay(10_000)
        }
    }
    var preview by remember { mutableStateOf<LobbyPreview?>(null) }
    var previewCount by remember { mutableStateOf(0 to 0) }
    var previewHost by remember { mutableStateOf<String?>(null) }
    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewWatching by remember { mutableStateOf<String?>(null) }
    var showDiary by remember { mutableStateOf(false) }
    LaunchedEffect(code) {
        if (code.length < 8) {
            preview = null
            previewHost = null
            previewTitle = null
            return@LaunchedEffect
        }
        preview = LobbyPreview.Loading
        delay(350)
        try {
            val result = SalaSession.preview(code)
            if (result["exists"]?.jsonPrimitive?.content == "true") {
                previewCount = (result["memberCount"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0) to
                    (result["maxMembers"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0)
                previewHost = (result["hostName"] as? JsonPrimitive)?.contentOrNull
                previewTitle = (result["title"] as? JsonPrimitive)?.contentOrNull
                previewWatching = (result["watching"] as? JsonPrimitive)?.contentOrNull
                preview = LobbyPreview.Found
            } else {
                previewHost = null
                previewTitle = null
                preview = LobbyPreview.Missing
            }
        } catch (_: SalaException) {
            previewHost = null
            previewTitle = null
            preview = LobbyPreview.Failed
        }
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val requests = social.requests.size
        LobbyTabs(
            listOf(
                stringResource(Res.string.sala_tab_join),
                stringResource(Res.string.sala_tab_create),
                stringResource(Res.string.sala_friends) + if (requests > 0) " ($requests)" else "",
            ),
            selected = tab,
            onSelect = { tab = it },
        )
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        when (tab) {
            0 -> {
                Text(stringResource(Res.string.sala_code_prompt), Modifier.fillMaxWidth(), color = muted, textAlign = TextAlign.Center)
                CodeBoxes(code) { code = it }
                val join: @Composable () -> Unit = {
                    NuvioPrimaryButton(stringResource(Res.string.sala_join_short), enabled = !busy && code.length == PARTY_CODE_LENGTH) {
                        enter { SalaSession.join(code, salaUserName(), salaUserAvatar()) }
                    }
                }
                if (preview == LobbyPreview.Found) {
                    NuvioSurfaceCard {
                        previewTitle?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                        previewHost?.takeIf { it.isNotBlank() }?.let { Text(stringResource(Res.string.sala_preview_host, it), color = muted) }
                        Text(stringResource(Res.string.sala_preview_found, previewCount.first, previewCount.second), color = muted)
                        previewWatching?.takeIf { it.isNotBlank() }?.let {
                            Text(stringResource(Res.string.sala_preview_watching, it), color = muted)
                        }
                        Spacer(Modifier.height(12.dp))
                        join()
                    }
                } else {
                    when (preview) {
                        LobbyPreview.Loading -> Text(stringResource(Res.string.sala_preview_checking), color = muted)
                        LobbyPreview.Missing -> Text(stringResource(Res.string.sala_error_code), color = MaterialTheme.colorScheme.error)
                        LobbyPreview.Failed -> Text(stringResource(Res.string.sala_preview_failed), color = muted)
                        else -> Unit
                    }
                    join()
                }
                if (social.rooms.isNotEmpty()) {
                    Text(stringResource(Res.string.sala_own_rooms), style = MaterialTheme.typography.titleMedium)
                    NuvioSurfaceCard {
                        social.rooms.forEach { room ->
                            LobbyRow(
                                title = room.title ?: room.watching ?: formatPartyCode(room.code),
                                subtitle = room.hostName.orEmpty(),
                                onClick = if (busy) null else ({ enter { SalaSession.join(room.code, salaUserName(), salaUserAvatar()) } }),
                                leading = { LobbyIcon(Icons.Rounded.Groups) },
                            ) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
                if (recent.isNotEmpty()) {
                    Text(stringResource(Res.string.sala_recent), style = MaterialTheme.typography.titleMedium)
                    NuvioSurfaceCard {
                        recent.forEach { sala ->
                            val formatted = formatPartyCode(sala.code)
                            LobbyRow(
                                title = sala.title.ifEmpty { formatted },
                                subtitle = if (sala.title.isEmpty()) stringResource(Res.string.sala_untitled) else formatted,
                                onClick = if (busy) null else ({ enter { SalaSession.join(sala.code, salaUserName(), salaUserAvatar()) } }),
                                leading = { LobbyIcon(Icons.Rounded.Groups) },
                            ) {
                                IconButton(onClick = {
                                    RecentSalas.forget(sala.code)
                                    recent = RecentSalas.list()
                                }) { Icon(Icons.Rounded.Close, stringResource(Res.string.sala_remove)) }
                            }
                        }
                    }
                }
            }
            1 -> {
                NuvioSurfaceCard {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LobbyIcon(Icons.Rounded.Add)
                        Text(stringResource(Res.string.sala_new_title), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(Res.string.sala_new_hint), color = muted, textAlign = TextAlign.Center)
                        NuvioPrimaryButton(stringResource(Res.string.sala_create), enabled = !busy) {
                            enter { SalaSession.create(salaUserName(), salaUserAvatar()) }
                        }
                    }
                }
                if (showDiary) SalaDiaryDialog { showDiary = false }
                NuvioSurfaceCard {
                    LobbyRow(
                        title = stringResource(Res.string.sala_diary),
                        onClick = if (busy) null else ({ showDiary = true }),
                        leading = { LobbyIcon(Icons.AutoMirrored.Rounded.MenuBook) },
                    ) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = muted) }
                }
            }
            else -> LobbyFriends(social)
        }
    }
}

/** Without a room there is nobody to invite to, so a friend can only be answered or removed. */
@Composable
private fun LobbyFriends(social: SalaSocialState) {
    val scope = rememberCoroutineScope()
    val failed = stringResource(Res.string.sala_error_connect)
    social.requests.forEach { person ->
        NuvioSurfaceCard {
            Text(stringResource(Res.string.sala_friend_asks, person.name))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { scope.launch { if (!SalaFriends.answer(person.id, true)) NuvioToastController.show(failed) } }) {
                    Text(stringResource(Res.string.sala_friend_accept))
                }
                TextButton(onClick = { scope.launch { SalaFriends.answer(person.id, false) } }) {
                    Text(stringResource(Res.string.sala_cancel))
                }
            }
        }
    }
    if (social.friends.isEmpty()) {
        Text(stringResource(Res.string.sala_friends_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    NuvioSurfaceCard {
        social.friends.sortedByDescending { it.online }.forEach { friend ->
            LobbyRow(
                title = friend.name,
                subtitle = stringResource(
                    when {
                        friend.inRoom -> Res.string.sala_friend_in_room
                        friend.online -> Res.string.sala_friend_online
                        else -> Res.string.sala_friend_offline
                    },
                ),
                leading = { PartyAvatar(name = friend.name, imageUrl = null, color = null, size = 40.dp) },
            ) {
                IconButton(onClick = { scope.launch { SalaFriends.remove(friend.id) } }) {
                    Icon(Icons.Rounded.Close, stringResource(Res.string.sala_remove))
                }
            }
        }
    }
}

@Composable
private fun LobbyTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(colors.onBackground.copy(alpha = 0.08f)).padding(4.dp)) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Box(
                Modifier.weight(1f).clip(CircleShape)
                    .background(if (active) colors.primary else colors.primary.copy(alpha = 0f))
                    .selectable(selected = active, role = Role.Tab) { onSelect(index) }
                    .heightIn(min = 44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (active) colors.onPrimary else colors.onBackground,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Eight boxes in two groups of four, over one hidden text field. */
@Composable
private fun CodeBoxes(code: String, onChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(Res.string.sala_code)
    BasicTextField(
        // The cursor is not drawn, so it stays at the end: typing and deleting act on the last box.
        value = TextFieldValue(code, TextRange(code.length)),
        onValueChange = { value -> onChange(value.text.filter(Char::isLetterOrDigit).uppercase().take(PARTY_CODE_LENGTH)) },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
        decorationBox = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(PARTY_CODE_LENGTH) { index ->
                    if (index == PARTY_CODE_LENGTH / 2) Spacer(Modifier.width(8.dp))
                    val shape = RoundedCornerShape(10.dp)
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(shape)
                            .background(colors.onBackground.copy(alpha = 0.1f))
                            .then(if (index == code.length) Modifier.border(1.dp, colors.primary, shape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { Text(code.getOrNull(index)?.toString().orEmpty(), style = MaterialTheme.typography.titleLarge) }
                }
            }
        },
    )
}

@Composable
private fun LobbyIcon(icon: ImageVector) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.1f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null) }
}

@Composable
private fun LobbyRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        trailing()
    }
}
