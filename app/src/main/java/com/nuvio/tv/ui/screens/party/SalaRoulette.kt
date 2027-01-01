package com.nuvio.tv.ui.screens.party

import androidx.compose.ui.graphics.lerp
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.core.party.SalaPlayback
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.core.party.SalaQueueItem
import com.nuvio.tv.core.party.SalaSession
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** What the server drew: the cards to show and which one won. */
internal class SalaDraw(val cards: List<SalaQueueItem>, val winner: Int)

private class DrawLook(val accent: Color) {
    val back = lerp(accent, Color.Black, .62f)
    val stripe = lerp(accent, Color.Black, .45f)
    val dark = lerp(accent, Color.Black, .85f)
    val light = lerp(accent, Color.White, .55f)
    val confetti = listOf(accent, light, lerp(accent, Color.Black, .25f), Color.White, lerp(accent, Color.White, .3f))
}

private const val DRAW_SECONDS = 7.6f

private fun seg(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun ease(x: Float) = if (x < .5f) 4 * x * x * x else 1 - (-2 * x + 2).pow(3) / 2
private fun overshoot(x: Float) = 1 + 2.7f * (x - 1).pow(3) + 1.7f * (x - 1).pow(2)
private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k

/** The roulette as cards: they come in, turn over, shuffle, fan out and the chosen one flips up. */
@Composable
internal fun SalaRouletteCards(draw: SalaDraw, onDone: () -> Unit) {
    // Card art follows the theme; the scrim stays dark so white text reads with any theme colour.
    val accent = NuvioTheme.colors.Secondary
    val look = remember(accent) { DrawLook(accent) }
    var t by remember(draw) { mutableFloatStateOf(0f) }
    LaunchedEffect(draw) {
        val start = withFrameMillis { it }
        while (t < DRAW_SECONDS) t = (withFrameMillis { it } - start) / 1000f
        onDone()
    }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .95f))) {
            val w = maxWidth.value
            val h = maxHeight.value
            val wide = w > h
            val cardHeight = minOf(w * (if (wide) .157f else .38f) * 1.53f, h * .43f)
            val cardWidth = cardHeight / 1.53f
            // Narrow screens overlap the cards so all of them stay in view.
            val gap = if (wide) minOf(cardWidth * 1.08f, w * .17f) else w * .14f
            val centerX = w / 2 - cardWidth / 2
            val centerY = h / 2 - cardHeight / 2
            val reveal = seg(t, 4.5f, 5.2f)
            val flip = ease(seg(t, 4.7f, 5.3f))
            val count = draw.cards.size
            val hot = if (t > 4f && t < 4.5f) ((t - 4f) * 12).toInt().coerceAtMost(5).let { if (it == 5) draw.winner else (it * 2 + 1) % count } else -1

            if (reveal > 0f) Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension * .75f
                rotate(t * 18f) {
                    for (i in 0 until 16) drawArc(
                        brush = Brush.radialGradient(listOf(look.accent.copy(alpha = .4f), Color.Transparent), center, radius),
                        startAngle = i * 22.5f, sweepAngle = 7f, useCenter = true,
                        topLeft = Offset(center.x - radius, center.y - radius), size = Size(radius * 2, radius * 2),
                        alpha = reveal,
                    )
                }
            }

            draw.cards.forEachIndexed { i, item ->
                val off = i - (count - 1) / 2f
                val fanX = centerX + off * gap
                val fanY = centerY + off * off * cardHeight * .03f
                val fanR = off * 4f
                var x = fanX
                var y = mix(h + 40, fanY, overshoot(seg(t, .1f + i * .1f, .7f + i * .1f)))
                var rotation = fanR
                var turn = 180 * ease(seg(t, 1.2f + i * .05f, 1.6f + i * .05f))
                var scale = 1f
                var z = 5f + i
                var alpha = 1f
                val pile = ease(seg(t, 1.6f, 2f))
                x = mix(x, centerX + off * 2, pile)
                y = mix(y, centerY - off * 2, pile)
                rotation = mix(rotation, off * 1.5f, pile)
                if (t > 2f && t < 3.5f) {
                    val p = (t - 2f) / 1.5f
                    val envelope = sin(PI.toFloat() * p)
                    val side = if (i % 2 == 1) 1f else -1f
                    val wave = sin(p * PI.toFloat() * 6 + i * .5f)
                    x += side * abs(wave) * cardWidth * .95f * envelope
                    y += sin(p * PI.toFloat() * 12 + i) * cardHeight * .06f * envelope
                    rotation += side * wave * 12 * envelope
                    z = (cos(p * PI.toFloat() * 6 + i * 2) + 1) * 4
                }
                if (t >= 3.5f) {
                    val out = overshoot(seg(t, 3.5f, 4f))
                    x = mix(centerX + off * 2, fanX, out)
                    y = mix(centerY - off * 2, fanY, out)
                    rotation = mix(off * 1.5f, fanR, out)
                    z = 5f + i
                }
                if (i == hot) {
                    y -= cardHeight * .12f
                    z = 20f
                }
                if (t >= 4.5f) {
                    if (i == draw.winner) {
                        val k = ease(reveal)
                        x = mix(fanX, centerX, k)
                        y = mix(fanY, centerY - cardHeight * .04f, k)
                        rotation = mix(fanR, 0f, k)
                        scale = 1 + .34f * overshoot(reveal).coerceAtLeast(0f)
                        z = 30f
                        turn = 180 * (1 - flip)
                    } else {
                        val fall = ease(seg(t, 4.6f + i * .05f, 5.3f + i * .05f))
                        y = fanY + fall * h
                        rotation = fanR + off * 25 * fall
                        alpha = 1 - fall
                    }
                }
                Card(
                    look = look,
                    item = item,
                    faceDown = turn > 90f,
                    lit = i == hot || (i == draw.winner && t >= 4.5f),
                    modifier = Modifier
                        .zIndex(z)
                        .offset(x.dp, y.dp)
                        .size(cardWidth.dp, cardHeight.dp)
                        .graphicsLayer {
                            rotationZ = rotation
                            rotationY = turn
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                            cameraDistance = 16 * density
                        },
                )
            }

            if (t > 5.1f) Canvas(Modifier.fillMaxSize().zIndex(40f)) {
                val d = t - 5.1f
                for (i in 0 until 60) {
                    val angle = i * 2.4f
                    val speed = (60 + (i % 9) * 30).dp.toPx()
                    drawRect(
                        look.confetti[i % look.confetti.size],
                        topLeft = Offset(center.x + cos(angle) * speed * d * 1.8f, center.y + sin(angle) * speed * d * 1.2f + 80.dp.toPx() * d * d),
                        size = Size(6.dp.toPx(), 11.dp.toPx()),
                        alpha = (2 - d).coerceIn(0f, 1f),
                    )
                }
            }

            val heading = when {
                t < 1.6f -> stringResource(R.string.sala_draw, draw.cards.size)
                t < 3.5f -> stringResource(R.string.sala_draw_shuffling)
                t < 5.1f -> stringResource(R.string.sala_draw_next)
                else -> stringResource(R.string.sala_draw_winner, draw.cards[draw.winner].drawTitle())
            }
            Text(
                heading,
                color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = (h * .06f).dp, start = 16.dp, end = 16.dp).zIndex(50f),
            )
            if (t > 5.6f) Text(
                stringResource(R.string.sala_draw_ready),
                color = Color.White.copy(alpha = .85f), fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).zIndex(50f),
            )
        }
    }
}

@Composable
private fun Card(look: DrawLook, item: SalaQueueItem, faceDown: Boolean, lit: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.clip(shape).border(3.dp, if (lit) look.light else Color.White.copy(alpha = .75f), shape)) {
        if (faceDown) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(look.back)
                var x = -size.height
                while (x < size.width) {
                    drawLine(look.stripe, Offset(x, size.height), Offset(x + size.height, 0f), 9.dp.toPx())
                    x += 26.dp.toPx()
                }
            }
            Box(Modifier.align(Alignment.Center).fillMaxWidth(.52f).aspectRatio(1f).clip(CircleShape).background(look.dark), Alignment.Center) {
                Text("A", color = look.light, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            val image = item.meta?.poster?.takeIf { it.isNotBlank() }
                ?: item.media.videoId?.takeIf { item.media.kind == "youtube" }?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(look.stripe, look.dark))))
            if (image != null) AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Text(
                item.drawTitle(),
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .85f)))).padding(8.dp),
            )
        }
    }
}

internal fun SalaQueueItem.drawTitle(): String =
    title?.takeIf { it.isNotBlank() } ?: meta?.title?.takeIf { it.isNotBlank() } ?: "YouTube"

/** Shows each draw of the room's roulette over whatever is on screen. */
@Composable
internal fun SalaRouletteHost(onStart: (SalaPlayback) -> Unit) {
    val scope = rememberCoroutineScope()
    var draw by remember { mutableStateOf<SalaDraw?>(null) }
    LaunchedEffect(Unit) { SalaSession.draws.collect { draw = it } }
    draw?.let {
        SalaRouletteCards(it) {
            draw = null
            val state = SalaSession.state.value
            val playback = state.room?.playback ?: return@SalaRouletteCards
            // Whoever spun it starts it, so it starts once.
            if (playback.by == state.memberId) scope.launch {
                SalaSession.sync(0, playing = true, rate = 1f, waiting = false, atMs = SalaSession.nowMs())
            }
            onStart(playback)
        }
    }
}
