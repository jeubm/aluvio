package com.nuvio.app.features.party.salas

import com.aluvio.salas.onePerPerson
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Close
import com.nuvio.app.core.ui.Menu
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.FloatingCover
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.nuvio
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

private const val FACES = 2
private const val OPEN_MS = 600
private const val CLOSE_MS = 450
private const val TUCK_AFTER_MS = 4_000L
private const val MAX_FLOATING = 6

/** Where the person left the button, for as long as the app lives. */
private object BubblePlace {
    var onLeft by mutableStateOf(false)
    /** Top of the button in pixels; null until it is dragged, so it follows the bars. */
    var top by mutableStateOf<Float?>(null)
    /** Room and last message from someone else when it was hidden: the next one brings it back. */
    var hiddenAt by mutableStateOf<Pair<String, String>?>(null)
}

/** The app's liquid glass, filled in by Android; without it the button is a plain dark pill. */
internal object SalaGlass {
    var surface: (@Composable (HazeState, Modifier) -> Unit)? = null
}

/** While the room button is on screen its menu already mutes and hangs up. */
internal var salaBubbleShowing by mutableStateOf(false)
    private set

private class Floating(val id: Int, val emoji: String)

/** How far the step between [from] and [to] has come, with a small overshoot (also on the way back). */
private fun step(open: Float, from: Float, to: Float): Float =
    EaseOutBack.transform(((open - from) / (to - from)).coerceIn(0f, 1f))

/** A pill that starts as a dot in its own middle; only the drawing changes, so it never moves. */
private data class DropShape(val grow: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val width = size.height + (size.width - size.height) * grow
        val left = (size.width - width) / 2
        return Outline.Rounded(RoundRect(left, 0f, left + width, size.height, CornerRadius(size.height / 2)))
    }
}

/** The way back to the open room, small and out of the way. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SalaBubble(
    allowed: Boolean,
    bottomPadding: Dp,
    /** What is behind the button, for the glass to blur. */
    hazeState: HazeState,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by SalaSession.state.collectAsStateWithLifecycle()
    val voice by SalaVoice.state.collectAsStateWithLifecycle()
    // The last room is kept so the button can animate away when it closes.
    var last by remember { mutableStateOf<SalaSnapshot?>(null) }
    state.room?.let { last = it }
    val room = last ?: return
    val lastOther = state.chat.lastOrNull { it.memberId != state.memberId }?.id.orEmpty()
    val visible = state.room != null && allowed && FloatingCover.count == 0 && BubblePlace.hiddenAt != room.roomId to lastOther
    SideEffect { salaBubbleShowing = visible }
    val unread = unreadChat(state.chat, SalaUi.seenChatId, state.memberId)
    val speaking = if (voice.joined) voice.speaking.map { it.ifEmpty { state.memberId.orEmpty() } }.toSet() else emptySet()
    // Whoever is talking shows first, then the others, then us.
    val members = room.members.onePerPerson(state.memberId).filter { it.connected }
        .sortedWith(compareBy({ it.id !in speaking }, { it.id == state.memberId }))

    val floating = remember { mutableStateListOf<Floating>() }
    var sent by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        SalaSession.reactions.collect {
            floating.add(Floating(sent++, it))
            if (floating.size > MAX_FLOATING) floating.removeAt(0)
        }
    }

    var touches by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf<Offset?>(null) }
    var tucked by remember { mutableStateOf(false) }
    LaunchedEffect(visible, unread, members.size, speaking, floating.size, touches, menu, drag == null) {
        tucked = false
        if (!menu && drag == null && speaking.isEmpty() && unread == 0) {
            delay(TUCK_AFTER_MS)
            tucked = true
        }
    }
    // A dot appears, widens and the faces pop in; leaving plays it backwards.
    val open = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        open.animateTo(if (visible) 1f else 0f, tween(if (visible) OPEN_MS else CLOSE_MS, easing = LinearEasing))
    }
    val hop = remember { Animatable(0f) }
    var counted by remember { mutableIntStateOf(unread) }
    LaunchedEffect(unread) {
        if (unread > counted) {
            hop.animateTo(-14f, tween(140))
            hop.animateTo(0f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMedium))
        }
        counted = unread
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val margin = with(density) { 8.dp.toPx() }
        var size by remember { mutableStateOf(IntSize.Zero) }
        val maxTop = (height - size.height - margin).coerceAtLeast(margin)
        val top = (BubblePlace.top ?: (maxTop - with(density) { bottomPadding.toPx() })).coerceIn(margin, maxTop)
        val rest = Offset(if (BubblePlace.onLeft) margin else width - size.width - margin, top)
        val place = remember { Animatable(rest, Offset.VectorConverter) }
        var placed by remember { mutableStateOf(false) }
        LaunchedEffect(rest, drag) {
            val held = drag
            // Until it has been measured it goes straight to its spot, without sliding there.
            if (held != null || !placed) {
                place.snapTo(held ?: rest)
                placed = size != IntSize.Zero
            } else place.animateTo(rest, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
        }
        val shrink by animateFloatAsState(if (tucked) 0.8f else 1f)
        val fade by animateFloatAsState(if (tucked) 0.6f else 1f)

        if (visible || open.value > 0f) {
            val dot = step(open.value, 0f, 0.3f)
            val grow = step(open.value, 0.2f, 0.65f)
            val shape = DropShape(grow)
            val label = stringResource(Res.string.sala_back_to_room)
            Box(
                Modifier
                    .offset { IntOffset(place.value.x.roundToInt(), (place.value.y + hop.value.dp.toPx()).roundToInt()) }
                    .onSizeChanged { size = it },
            ) {
                Box(
                    Modifier
                        .graphicsLayer {
                            scaleX = shrink * dot
                            scaleY = shrink * dot
                            alpha = fade
                        }
                        .padding(8.dp),
                ) {
                    val glass = MaterialTheme.colorScheme.onSurface
                    val surface = SalaGlass.surface
                    Surface(
                        shape = shape,
                        color = if (surface != null) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
                        contentColor = glass,
                        shadowElevation = if (surface != null) 0.dp else 6.dp,
                        border = if (surface != null) null
                        else BorderStroke(1.dp, Brush.verticalGradient(listOf(glass.copy(alpha = 0.27f), glass.copy(alpha = 0.03f)))),
                        modifier = Modifier
                            .semantics { contentDescription = label }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { drag = place.value },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        menu = false
                                        drag = (drag ?: place.value) + amount
                                    },
                                    onDragEnd = {
                                        drag?.let {
                                            BubblePlace.onLeft = it.x + this.size.width / 2 < width / 2
                                            BubblePlace.top = it.y
                                        }
                                        drag = null
                                    },
                                    onDragCancel = { drag = null },
                                )
                            }
                            .clip(shape)
                            .combinedClickable(
                                onClick = {
                                    if (unread > 0) SalaUi.tab = 0
                                    onOpen()
                                },
                                onLongClick = {
                                    touches++
                                    menu = true
                                },
                            ),
                    ) {
                        Box {
                            // The glass draws its own pill, as wide as the drop has grown.
                            surface?.invoke(
                                hazeState,
                                Modifier.matchParentSize().layout { measurable, constraints ->
                                    val full = constraints.maxWidth
                                    val width = (constraints.maxHeight + (full - constraints.maxHeight) * grow).roundToInt()
                                        .coerceAtLeast(1)
                                    val placeable = measurable.measure(Constraints.fixed(width, constraints.maxHeight))
                                    layout(full, constraints.maxHeight) { placeable.place((full - width) / 2, 0) }
                                },
                            )
                            Row(
                                Modifier.animateContentSize(spring(Spring.DampingRatioMediumBouncy)).padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Negative spacing so the overlap also narrows the pill.
                                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                                    members.take(FACES).forEachIndexed { index, member ->
                                        key(member.id) {
                                            BubbleFace(member, grown = step(open.value, 0.4f + index * 0.15f, 0.8f + index * 0.15f), speaking = member.id in speaking, quiet = speaking.isNotEmpty() && member.id !in speaking)
                                        }
                                    }
                                }
                                if (members.size > FACES) {
                                    Text("+${members.size - FACES}", Modifier.padding(start = 6.dp, end = 4.dp).alpha(grow.coerceIn(0f, 1f)), style = MaterialTheme.typography.labelLarge)
                                }
                                if (voice.joined) {
                                    Icon(
                                        if (voice.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                        null,
                                        Modifier.padding(start = 4.dp).size(18.dp).alpha(grow.coerceIn(0f, 1f)),
                                        tint = if (voice.muted) glass else MaterialTheme.nuvio.colors.success,
                                    )
                                }
                            }
                        }
                    }
                    BubbleMenu(menu, state, room, voice, onDismiss = { menu = false }, onHide = {
                        BubblePlace.hiddenAt = room.roomId to lastOther
                    })
                }
                androidx.compose.animation.AnimatedVisibility(
                    unread > 0 && visible,
                    Modifier.align(Alignment.TopStart),
                    enter = scaleIn(spring(Spring.DampingRatioHighBouncy)),
                    exit = scaleOut(),
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                        Text(
                            if (unread > 99) "99+" else unread.toString(),
                            Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }

        if (visible) {
            floating.forEach { item ->
                key(item.id) {
                    val rise = remember { Animatable(0f) }
                    LaunchedEffect(Unit) {
                        rise.animateTo(1f, tween(1_600))
                        floating.remove(item)
                    }
                    Box(
                        Modifier
                            .offset {
                                val sway = ((item.id % 3) - 1) * 18.dp.toPx()
                                IntOffset(
                                    (place.value.x + size.width / 3 + sway * rise.value).roundToInt(),
                                    (place.value.y - 96.dp.toPx() * rise.value).roundToInt(),
                                )
                            }
                            .graphicsLayer { alpha = 1f - rise.value * rise.value },
                    ) {
                        // The same picture the room shows for that emoji.
                        androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.headlineSmall) { SalaText(item.emoji) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleFace(member: SalaMember, grown: Float, speaking: Boolean, quiet: Boolean) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(Spring.DampingRatioMediumBouncy)) }
    val ring = if (speaking) {
        val pulse by rememberInfiniteTransition().animateFloat(2f, 4f, infiniteRepeatable(tween(450), RepeatMode.Reverse))
        BorderStroke(pulse.dp, MaterialTheme.nuvio.colors.success)
    } else {
        BorderStroke(2.dp, MaterialTheme.colorScheme.surfaceContainer)
    }
    Box(
        Modifier
            .scale(appear.value * grown)
            .alpha(if (quiet) 0.55f else 1f)
            .size(34.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .border(ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(member.name.take(1).uppercase(), style = MaterialTheme.typography.labelLarge)
        val avatar = member.avatar
        if (avatar?.startsWith("https://") == true) {
            AsyncImage(avatar, null, Modifier.padding(2.dp).size(30.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        }
    }
}

/** What a long press offers. */
@Composable
private fun BubbleMenu(
    open: Boolean,
    state: SalaState,
    room: SalaSnapshot,
    voice: SalaVoiceState,
    onDismiss: () -> Unit,
    onHide: () -> Unit,
) {
    val share = rememberSalaShare(room.inviteCode)
    val hidden = stringResource(Res.string.sala_bubble_hidden)
    var leaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Menu(expanded = open, onDismissRequest = onDismiss) {
        @Composable
        fun item(icon: ImageVector, label: String, tint: Color = MaterialTheme.nuvio.colors.textPrimary, action: () -> Unit) {
            DropdownMenuItem(
                text = { Text(label, color = tint) },
                leadingIcon = { Icon(icon, null, tint = tint) },
                onClick = { onDismiss(); action() },
            )
        }
        if (voice.joined) {
            item(if (voice.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, stringResource(if (voice.muted) Res.string.sala_voice_unmute else Res.string.sala_voice_mute)) {
                SalaVoice.setMuted(!voice.muted)
            }
            item(Icons.Rounded.CallEnd, stringResource(Res.string.sala_voice_leave)) { SalaVoice.leave() }
        }
        item(Icons.Rounded.PersonAdd, stringResource(Res.string.sala_invite_short), action = share)
        item(Icons.Rounded.VisibilityOff, stringResource(Res.string.sala_bubble_hide)) {
            onHide()
            scope.launch { NuvioToastController.show(hidden) }
        }
        item(Icons.Rounded.Close, stringResource(if (state.isHost) Res.string.sala_end else Res.string.sala_leave), MaterialTheme.colorScheme.error) { leaving = true }
    }
    NuvioStatusModal(
        title = stringResource(if (state.isHost) Res.string.sala_end_title else Res.string.sala_leave_title),
        message = stringResource(if (state.isHost) Res.string.sala_end_message else Res.string.sala_leave_message),
        isVisible = leaving,
        destructive = true,
        confirmText = stringResource(if (state.isHost) Res.string.sala_end else Res.string.sala_leave),
        dismissText = stringResource(Res.string.sala_cancel),
        onConfirm = {
            leaving = false
            if (state.isHost) {
                RecentSalas.forget(room.inviteCode)
                SalaSession.end()
            } else {
                SalaSession.leave()
            }
        },
        onDismiss = { leaving = false },
    )
}
