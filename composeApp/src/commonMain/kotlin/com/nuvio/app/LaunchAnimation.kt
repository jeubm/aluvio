package com.nuvio.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nuvio.app.features.settings.AppIconOption
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

internal val LocalLaunchAnimationLoading = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

internal val LocalLaunchIcon = staticCompositionLocalOf { AppIconOption.ORIGINAL }

/**
 * Splash animado de Aluvio (~4,1 s). Las medidas salen de `maquetas/mezcla.html`
 * (MEZCLA dur=3.4; perro=140; letra=44; sep=14; grosor=8; aire=0.7); el dibujo está en
 * las coordenadas de 432 del logo.
 *
 * 1. Se abren los ojos solos.
 * 2. Las piezas entran, cada una por su lado, y forman el perrito vacío.
 * 3. Un líquido de colores lo llena y aparecen los colores reales.
 * 4. Se aparta y las letras de "Aluvio" saltan una a una.
 * 5. Ladea la cabeza a la izquierda, parpadea dos veces y vuelve (`maquetas/splash3.py`).
 */
@Composable
internal fun LaunchAnimation(onFinished: () -> Unit) {
    val currentOnFinished by rememberUpdatedState(onFinished)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val progress = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }

    LaunchedEffect(lifecycle) {
        lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        // Start-up work stalls the first frames; wait for three smooth ones (60 frames at most).
        var previous = withFrameNanos { it }
        var smooth = 0
        var frames = 0
        while (smooth < 3 && frames++ < 60) {
            val now = withFrameNanos { it }
            smooth = if (now - previous < 25_000_000L) smooth + 1 else 0
            previous = now
        }
        progress.animateTo(
            targetValue = END_MS.toFloat() / DURATION_MS,
            animationSpec = tween(durationMillis = END_MS, easing = LinearEasing)
        )
        delay(220)
        exitAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
        )
        currentOnFinished()
    }

    val paths = remember { AluvioMascotPaths() }
    val measurer = rememberTextMeasurer(cacheSize = 16) // palabra, letras y prefijos
    val textStyle = LocalTextStyle.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exitAlpha.value }
            .background(Color(0xFF0E0E14))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawLockup(progress.value, paths, measurer, textStyle)
        }
    }
}

/** The entrance is timed as fractions of this; the head tilt runs past it, in milliseconds. */
private const val DURATION_MS = 3400
private const val END_MS = 4130
private const val TILT_DEGREES = -15f // to the left, away from the word
private val Neck = Offset(216f, 280f) // what the head turns around
private const val MASCOT_DP = 140f
private const val WORD_DP = 44f
private const val GAP_DP = 14f
private const val STROKE = 8f // coordenadas del logo; el mismo en todas las líneas
private const val AIR = 0.7f // separa las piezas respecto al logo original
private const val EYE_R = 22.4f - 3.5f * AIR
private const val WORD = "Aluvio"

private val Ink = Color(0xFF030309)
private val Fur = Color(0xFF49494C)
private val Hollow = Color(0xFF1C1C26)
private val Cyan = Color(0xFF22D3EE)
private val EyeRing = Color(0xFF67E8F9)
private val Indigo = Color(0xFF6366F1)
private val Pink = Color(0xFFF674BE)
private val Brow = Color(0xFFC9996C)
private val Rainbow = Brush.linearGradient(
    colors = listOf(Cyan, Color(0xFFA855F7), Indigo),
    start = Offset(90f, 60f),
    end = Offset(340f, 300f)
)
private val Line = Stroke(width = STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.drawLockup(
    t: Float,
    paths: AluvioMascotPaths,
    measurer: TextMeasurer,
    baseStyle: TextStyle
) {
    val unit = 1.dp.toPx()
    val scaleFactor = MASCOT_DP * unit / 432f
    // toSp() de un dp: la palabra no cambia con la letra grande del sistema y no se descuadra.
    val style = baseStyle.merge(
        TextStyle(color = Color(0xFFF3F4F8), fontSize = WORD_DP.dp.toSp(), fontWeight = FontWeight.SemiBold)
    )
    val wordWidth = measurer.measure(WORD, style).size.width
    val mascotWidth = 252f * scaleFactor // lo que ocupa a la vista, de x=90 a x=342
    val left = center.x - (mascotWidth + GAP_DP * unit + wordWidth) / 2f
    val centered = center.x - 216f * scaleFactor
    val x = centered + (left - 90f * scaleFactor - centered) * easeInOutCubic(segment(t, 0.64f, 0.76f))

    withTransform({
        translate(x, center.y - (206f + 11f * AIR) * scaleFactor)
        scale(scaleFactor, scaleFactor, pivot = Offset.Zero)
    }) {
        drawMascot(t, paths)
    }

    // La palabra empieza cuando el perrito ya se apartó.
    WORD.forEachIndexed { index, ch ->
        val start = 0.77f + index * 0.022f
        val p = segment(t, start, start + 0.11f)
        if (p <= 0f) return@forEachIndexed
        val letter = measurer.measure(ch.toString(), style)
        val before = measurer.measure(WORD.take(index), style).size.width
        val baseline = center.y + (WORD_DP * 0.34f - 18f * (1f - easeOutBack(p))) * unit
        drawText(
            textLayoutResult = letter,
            topLeft = Offset(left + mascotWidth + GAP_DP * unit + before, baseline - letter.firstBaseline),
            alpha = (p * 2f).coerceAtMost(1f)
        )
    }
}

private fun DrawScope.drawMascot(t: Float, paths: AluvioMascotPaths) {
    val liquid = easeInOutCubic(segment(t, 0.54f, 0.70f))
    val real = easeInOutCubic(segment(t, 0.71f, 0.79f))
    val ms = t * DURATION_MS
    val landing = segment(t, 0.44f, 0.56f).let { 11f * sin(it * PI.toFloat() * 3f) * (1f - it) }
    // The bone swings again while the head tilts.
    val swing = landing + segment(ms, 3080f, END_MS.toFloat()).let { 14f * sin(it * PI.toFloat() * 5f) * (1f - it) }
    val tilt = TILT_DEGREES * easeOutBack(segment(ms, 3030f, 3380f)) * (1f - easeOutBack(segment(ms, 3780f, 4130f)))

    // El perrito vacío queda opaco debajo mientras entra el color real: sin transparencias dobles.
    if (real < 1f) drawHollowMascot(t, paths, liquid, swing)
    layer(real) { drawRealMascot(paths, swing, tilt) }
    rotate(tilt, pivot = Neck) { drawEyes(t, liquid) }
}

private fun DrawScope.drawHollowMascot(t: Float, paths: AluvioMascotPaths, liquid: Float, swing: Float) {
    val level = 350f - 330f * liquid
    val drift = (t * 520f) % 160f - 160f

    fun vessel(shape: Path, border: Color, fixedLiquid: Color? = null) {
        drawPath(shape, Hollow)
        if (liquid > 0f) {
            clipPath(shape) {
                val crest = wave(drift, level - 22f)
                drawPath(crest, fixedLiquid ?: Cyan, alpha = 0.6f)
                if (fixedLiquid != null) {
                    drawPath(wave(drift, level), fixedLiquid)
                } else {
                    drawPath(wave(drift, level), Rainbow)
                }
            }
        }
        drawPath(shape, border, style = Line)
        drawPath(shape, Ink, alpha = liquid, style = Line)
    }

    entering(t, 0.24f, dx = -70f, dy = 0f) {
        translate(0f, 12f * AIR) { vessel(paths.collar, border = Pink, fixedLiquid = Pink) }
    }
    if (t > 0.13f) {
        layer(segment(t, 0.13f, 0.20f)) {
            translate(0f, 45f * (1f - easeOutCubic(segment(t, 0.13f, 0.25f)))) {
                drawPath(paths.silhouette, Hollow)
                if (liquid > 0f) {
                    clipPath(paths.silhouette) {
                        drawPath(wave(drift, level - 22f), Cyan, alpha = 0.6f)
                        drawPath(wave(drift, level), Rainbow)
                    }
                }
                drawPath(paths.silhouette, Rainbow, style = Line)
                drawPath(paths.silhouette, Ink, alpha = liquid, style = Line)
                drawPath(paths.ears, Cyan, style = Line)
            }
        }
    }
    entering(t, 0.29f, dx = 0f, dy = -22f) { drawBrows(paths) }
    entering(t, 0.33f, dx = 0f, dy = 26f) { drawMuzzle(paths, if (liquid > 0.6f) Ink else Indigo) }
    entering(t, 0.38f, dx = 0f, dy = 80f) {
        hanging(swing) { vessel(paths.bone, border = Color.White) }
    }
}

private fun DrawScope.drawRealMascot(paths: AluvioMascotPaths, swing: Float, tilt: Float) {
    // Only seen when the head tilts: without it the background shows above the collar.
    if (tilt != 0f) {
        drawPath(paths.neck, Fur)
        drawPath(paths.neckSides, Ink, style = Line)
    }
    translate(0f, 12f * AIR) {
        drawPath(paths.collar, Pink)
        drawPath(paths.collar, Ink, style = Line)
        drawPath(paths.collarDivider, Ink, style = Line)
    }
    rotate(tilt, pivot = Neck) {
        drawPath(paths.silhouette, Fur)
        clipPath(paths.silhouette) {
            drawPath(paths.cheekLeft, Color(0xFF757477))
            drawPath(paths.cheekRight, Color(0xFF757477))
        }
        drawPath(paths.silhouette, Ink, style = Line)
        drawPath(paths.ears, Color(0xFF222226))
        drawBrows(paths)
        drawMuzzle(paths, Ink)
    }
    hanging(swing) {
        drawPath(paths.bone, Color(0xFFDAD9DA))
        drawPath(paths.bone, Ink, style = Line)
    }
}

private fun DrawScope.drawBrows(paths: AluvioMascotPaths) {
    translate(0f, -11f * AIR) {
        drawPath(paths.browLeft, Brow, style = Line)
        drawPath(paths.browRight, Brow, style = Line)
    }
}

private fun DrawScope.drawMuzzle(paths: AluvioMascotPaths, color: Color) {
    scale(1f - 0.12f * AIR, pivot = Offset(216f, 230f)) {
        drawPath(paths.muzzleArch, color, style = Line)
        drawPath(paths.mouth, color, style = Line)
        drawOval(color, topLeft = Offset(206.5f, 219.5f), size = Size(19f, 17f))
    }
}

private fun DrawScope.drawEyes(t: Float, liquid: Float) {
    // Start-up can hold the first frame: draw nothing rather than two flat slivers.
    if (t <= 0.02f) return
    val ms = t * DURATION_MS
    val blink = (1f - sin(PI.toFloat() * segment(ms, 3330f, 3530f))) *
        (1f - sin(PI.toFloat() * segment(ms, 3560f, 3760f)))
    val open = (easeOutCubic(segment(t, 0.01f, 0.08f)) * blink).coerceAtLeast(0.08f)
    for (x in listOf(179f, 253f)) {
        val eye = Offset(x, 185f)
        scale(scaleX = 1f, scaleY = open, pivot = eye) {
            drawCircle(Ink, radius = EYE_R, center = eye)
            // Sin aro, los ojos negros no se ven sobre el fondo antes de llenarse.
            drawCircle(EyeRing, radius = EYE_R, center = eye, alpha = 1f - liquid, style = Line)
            drawCircle(Color.White, radius = EYE_R * 0.36f, center = Offset(x - EYE_R * 0.22f, 185f - EYE_R * 0.27f))
        }
    }
}

/** Entrada corta de una pieza: aparece mientras se desliza desde (dx, dy) con un rebote. */
private fun DrawScope.entering(t: Float, start: Float, dx: Float, dy: Float, draw: DrawScope.() -> Unit) {
    if (t <= start) return
    val p = segment(t, start, start + 0.12f)
    val rest = 1f - easeOutBack(p)
    layer(p * 3f) { translate(dx * rest, dy * rest, draw) }
}

private fun DrawScope.hanging(swing: Float, draw: DrawScope.() -> Unit) {
    translate(0f, 22f * AIR) { rotate(swing, pivot = Offset(216f, 305f), block = draw) }
}

/** Opacidad de grupo: las piezas superpuestas se funden juntas, no una a través de otra. */
private fun DrawScope.layer(alpha: Float, draw: DrawScope.() -> Unit) {
    if (alpha <= 0f) return
    if (alpha >= 1f) return draw()
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(-200f, -200f, 632f, 632f), Paint().apply { this.alpha = alpha })
        draw()
        canvas.restore()
    }
}

/** Superficie del líquido: nueve medias ondas y relleno hasta abajo. */
private fun wave(drift: Float, y: Float): Path = Path().apply {
    moveTo(-160f + drift, y)
    repeat(9) { i -> relativeQuadraticTo(40f, if (i % 2 == 0) -24f else 24f, 80f, 0f) }
    lineTo(560f + drift, 430f)
    lineTo(-160f + drift, 430f)
    close()
}

/** Trazos del logo (viewBox 0 0 432 432). */
private class AluvioMascotPaths {
    private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()

    val silhouette = parse(
        "M193 117 Q216 114 239 117 C248 94 262 59 274 59 C291 59 306 128 305 152 " +
            "C334 156 342 184 315 185 C344 195 343 221 315 213 C344 228 333 254 308 242 " +
            "C330 270 276 291 216 291 C156 291 102 270 124 242 C99 254 88 228 117 213 " +
            "C89 221 88 195 117 185 C90 184 98 156 127 152 C126 128 141 59 158 59 " +
            "C170 59 184 94 193 117 Z"
    )
    val collar = parse("M127 261 L305 261 V290 C305 305 260 317 216 317 S127 305 127 290 Z")
    val collarDivider = parse("M216 290 V317")
    val neck = parse("M142 232 L129 272 H303 L290 232 Z")
    val neckSides = parse("M142 232 L129 270 M290 232 L303 270")
    val cheekLeft = parse("M83 205 C122 167 175 185 169 226 Q166 250 133 276 H83 Z")
    val cheekRight = parse("M349 205 C310 167 257 185 263 226 Q266 250 299 276 H349 Z")
    val ears = parse("M150 127 Q151 113 156 98 Q159 91 163 98 Q170 111 172 122 Q173 125 169 126 L156 132 Q149 134 150 127 Z M282 127 Q281 113 276 98 Q273 91 269 98 Q262 111 260 122 Q259 125 263 126 L276 132 Q283 134 282 127 Z")
    val browLeft = parse("M171 156 H186")
    val browRight = parse("M246 156 H261")
    val muzzleArch = parse("M189 217 C201 199 231 199 243 217")
    val mouth = parse("M206.5 257 L216 236 L225.5 257")
    val bone = parse(
        "M205 317 H227 C233 304 256 313 248 329 C256 345 233 354 227 341 H205 " +
            "C199 354 176 345 184 329 C176 313 199 304 205 317 Z"
    )
}

private fun segment(t: Float, start: Float, end: Float): Float =
    ((t - start) / (end - start)).coerceIn(0f, 1f)

private fun easeOutCubic(x: Float): Float {
    val inv = 1f - x.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
}

private fun easeOutBack(x: Float): Float {
    if (x <= 0f) return 0f
    val inv = x.coerceAtMost(1f) - 1f
    return 1f + 2.7f * inv * inv * inv + 1.7f * inv * inv
}

private fun easeInOutCubic(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return if (c < 0.5f) 4f * c * c * c else 1f - (-2f * c + 2f).let { it * it * it } / 2f
}
