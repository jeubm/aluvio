package com.nuvio.app

import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.toArgb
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
import kotlin.math.abs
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
 * 1. Entra la cabeza y ahí abre los ojos.
 * 2. Las piezas entran, cada una por su lado, y forman la perrita en tonos mostaza.
 * 3. Un líquido dorado lo llena y aparecen los colores reales (`maquetas/splash24.py`, tonos mostaza).
 * 4. Se aparta y las letras de "Aluvio" saltan una a una.
 * 5. Ladea la cabeza a la izquierda, parpadea dos veces y vuelve (`maquetas/splash17.py`).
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
    // El fondo y los tonos siguen el color de acento del tema.
    val accent = MaterialTheme.colorScheme.primary
    val before = remember(accent) { toned(com.aluvio.accentTones(accent.toArgb())) }
    val ink = remember(accent) { Color(com.aluvio.inkOn(accent.toArgb())) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exitAlpha.value }
            .background(accent)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawLockup(progress.value, paths, measurer, textStyle, before, ink)
        }
    }
}

/** The entrance is timed as fractions of this; the head tilt runs past it, in milliseconds. */
private const val DURATION_MS = 3400
private const val END_MS = 4130
private const val TILT_DEGREES = -15f // to the left, away from the word
private const val MASCOT_DP = 140f
private const val WORD_DP = 44f
private const val GAP_DP = 14f
private const val WORD = "Aluvio"

/** El dibujo usa las coordenadas de `01-Frontal.svg`; una unidad suya son estas del lienzo de 432. */
private const val ART = 0.5629f
private val Middle = Offset(320f, 291.9f) // centro visual del dibujo
private val Neck = Offset(320f, 270f) // what the head turns around
private val Hang = Offset(320f, 490f) // de donde cuelga la placa
private val EyeCenters = listOf(Offset(241f, 269f), Offset(399f, 269f))

private val Ink = Color(com.aluvio.AluvioColors.INK)
private val Fur = Color(com.aluvio.AluvioColors.FUR)
private val CollarPink = Color(com.aluvio.AluvioColors.COLLAR_PINK)
private val Blush = Color(com.aluvio.AluvioColors.BLUSH)
private val Cheek = Color(com.aluvio.AluvioColors.CHEEK)
private val Brow = Color(com.aluvio.AluvioColors.BROW)
private val Iris = Color(com.aluvio.AluvioColors.IRIS)
private val Spark = Color(com.aluvio.AluvioColors.SPARK)
private val Tongue = Color(com.aluvio.AluvioColors.TONGUE)
private val TongueLine = Color(com.aluvio.AluvioColors.TONGUE_LINE)
private val TagGold = Color(com.aluvio.AluvioColors.TAG_GOLD)
private val RingGold = Color(com.aluvio.AluvioColors.RING_GOLD)

private fun toned(tones: LongArray): (Color) -> Color = { Color(com.aluvio.tone(it.toArgb(), tones)) }
private val gold = toned(com.aluvio.AluvioColors.GOLD_TONES)

private fun line(width: Float) = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)

private val Outline = line(19f)
private val CollarStroke = line(14f)
private val TuftStroke = line(13f)
private val BlushStroke = line(11f)
private val SmileStroke = line(15f)
private val TongueStroke = line(10f)
private val TongueCrease = line(5f)
private val IrisStroke = line(6f)

private fun DrawScope.drawLockup(
    t: Float,
    paths: AluvioMascotPaths,
    measurer: TextMeasurer,
    baseStyle: TextStyle,
    before: (Color) -> Color,
    ink: Color
) {
    val unit = 1.dp.toPx()
    val logoScale = MASCOT_DP * unit / 432f
    val scaleFactor = logoScale * ART
    // toSp() de un dp: la palabra no cambia con la letra grande del sistema y no se descuadra.
    val style = baseStyle.merge(
        TextStyle(color = ink, fontSize = WORD_DP.dp.toSp(), fontWeight = FontWeight.SemiBold)
    )
    val wordWidth = measurer.measure(WORD, style).size.width
    val mascotWidth = 252f * logoScale // lo que ocupa a la vista
    val left = center.x - (mascotWidth + GAP_DP * unit + wordWidth) / 2f
    val x = center.x + (left + mascotWidth / 2f - center.x) * easeInOutCubic(segment(t, 0.64f, 0.76f))

    withTransform({
        translate(x - Middle.x * scaleFactor, center.y - Middle.y * scaleFactor)
        scale(scaleFactor, scaleFactor, pivot = Offset.Zero)
    }) {
        drawMascot(t, paths, before)
    }

    // La palabra empieza cuando el perrito ya se apartó.
    WORD.forEachIndexed { index, ch ->
        val start = 0.77f + index * 0.022f
        val p = segment(t, start, start + 0.11f)
        if (p <= 0f) return@forEachIndexed
        val letter = measurer.measure(ch.toString(), style)
        val typed = measurer.measure(WORD.take(index), style).size.width
        val baseline = center.y + (WORD_DP * 0.34f - 18f * (1f - easeOutBack(p))) * unit
        drawText(
            textLayoutResult = letter,
            topLeft = Offset(left + mascotWidth + GAP_DP * unit + typed, baseline - letter.firstBaseline),
            alpha = (p * 2f).coerceAtMost(1f)
        )
    }
}

private fun DrawScope.drawMascot(t: Float, paths: AluvioMascotPaths, before: (Color) -> Color) {
    val liquid = easeInOutCubic(segment(t, 0.54f, 0.70f))
    val real = easeInOutCubic(segment(t, 0.71f, 0.79f))
    val ms = t * DURATION_MS
    val landing = segment(t, 0.44f, 0.56f).let { 11f * sin(it * PI.toFloat() * 3f) * (1f - it) }
    // The bone swings again while the head tilts.
    val swing = landing + segment(ms, 3080f, END_MS.toFloat()).let { 14f * sin(it * PI.toFloat() * 5f) * (1f - it) }
    val tilt = TILT_DEGREES * easeOutBack(segment(ms, 3030f, 3380f)) * (1f - easeOutBack(segment(ms, 3780f, 4130f)))

    // En tonos mostaza hasta que sube el dorado; queda opaco debajo mientras entra el color real.
    if (real < 1f) {
        drawDog(t, paths, swing, tilt, before)
        if (liquid > 0f) {
            val level = (350f - 330f * liquid) / ART - 40f
            val drift = ((t * 520f) % 160f - 160f) / ART
            clipPath(wave(drift, level)) { drawDog(t, paths, swing, tilt, gold) }
        }
    }
    layer(real) { drawDog(t, paths, swing, tilt) { it } }
}

/** La cabeza gira y baja un poco, para no separarse del collar. */
private fun DrawScope.head(tilt: Float, draw: DrawScope.() -> Unit) {
    translate(0f, 0.5f * abs(tilt)) { rotate(tilt, pivot = Neck, block = draw) }
}

/** La perrita entera; cada pieza entra a su tiempo y [paint] decide con qué tono se ve. */
private fun DrawScope.drawDog(
    t: Float,
    paths: AluvioMascotPaths,
    swing: Float,
    tilt: Float,
    paint: (Color) -> Color
) {
    val ink = paint(Ink)
    entering(t, 0.24f, dx = -70f, dy = 0f) {
        drawPath(paths.collar, paint(CollarPink))
        drawPath(paths.collar, ink, style = CollarStroke)
    }
    head(tilt) {
        if (t > 0.01f) {
            layer(segment(t, 0.01f, 0.08f)) {
                translate(0f, 45f / ART * (1f - easeOutCubic(segment(t, 0.01f, 0.13f)))) {
                    paths.ears.forEach {
                        drawPath(it, paint(Fur))
                        drawPath(it, ink, style = Outline)
                    }
                    drawPath(paths.head, paint(Fur))
                    drawPath(paths.headEdge, ink, style = Outline)
                    drawPath(paths.tufts, ink, style = TuftStroke)
                    drawPath(paths.cheeks, paint(Cheek))
                    drawPath(paths.blush, paint(Blush), style = BlushStroke)
                }
            }
        }
        entering(t, 0.29f, dx = 0f, dy = -22f) { drawPath(paths.brows, paint(Brow)) }
        entering(t, 0.33f, dx = 0f, dy = 26f) {
            drawPath(paths.nose, ink)
            drawPath(paths.tongue, paint(Tongue))
            drawPath(paths.tongue, ink, style = TongueStroke)
            drawPath(paths.tongueCrease, paint(TongueLine), style = TongueCrease)
            drawPath(paths.smile, ink, style = SmileStroke)
        }
        drawEyes(t, paint)
    }
    entering(t, 0.38f, dx = 0f, dy = 80f) {
        rotate(swing, pivot = Hang) {
            val ring = Offset(309f, 472f)
            val ringSize = Size(22f, 36f)
            val corner = CornerRadius(11f, 11f)
            drawRoundRect(paint(RingGold), ring, ringSize, corner)
            drawRoundRect(ink, ring, ringSize, corner, style = TongueStroke)
            drawPath(paths.bone, paint(TagGold))
            drawPath(paths.bone, ink, style = BlushStroke)
        }
    }
}

private fun DrawScope.drawEyes(t: Float, paint: (Color) -> Color) {
    // Los ojos llegan con la cabeza ya puesta, nunca solos.
    if (t <= 0.06f) return
    val ms = t * DURATION_MS
    val blink = (1f - sin(PI.toFloat() * segment(ms, 3330f, 3530f))) *
        (1f - sin(PI.toFloat() * segment(ms, 3560f, 3760f)))
    val open = (easeOutCubic(segment(t, 0.09f, 0.16f)) * blink).coerceAtLeast(0.08f)
    EyeCenters.forEachIndexed { index, eye ->
        val side = if (index == 0) -1f else 1f // los dos ojos se miran
        scale(scaleX = 1f, scaleY = open, pivot = eye) {
            drawCircle(paint(Ink), radius = 32.5f, center = eye)
            drawPath(
                Path().apply {
                    moveTo(eye.x + side * 23f, eye.y + 6f)
                    quadraticTo(eye.x + side * 18f, eye.y + 26f, eye.x - side * 4f, eye.y + 23f)
                },
                paint(Iris),
                style = IrisStroke
            )
            drawCircle(paint(Spark), radius = 9.5f, center = Offset(eye.x - side * 9f, eye.y - 11f))
        }
    }
}

/** Entrada corta de una pieza: aparece mientras se desliza desde (dx, dy) con un rebote. */
private fun DrawScope.entering(t: Float, start: Float, dx: Float, dy: Float, draw: DrawScope.() -> Unit) {
    if (t <= start) return
    val p = segment(t, start, start + 0.12f)
    val rest = (1f - easeOutBack(p)) / ART
    layer(p * 3f) { translate(dx * rest, dy * rest, draw) }
}

/** Opacidad de grupo: las piezas superpuestas se funden juntas, no una a través de otra. */
private fun DrawScope.layer(alpha: Float, draw: DrawScope.() -> Unit) {
    if (alpha <= 0f) return
    if (alpha >= 1f) return draw()
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(-400f, -400f, 1100f, 1100f), Paint().apply { this.alpha = alpha })
        draw()
        canvas.restore()
    }
}

/** Superficie del líquido: nueve medias ondas y relleno hasta abajo. */
private fun wave(drift: Float, y: Float): Path = Path().apply {
    moveTo(-160f / ART + drift, y)
    repeat(9) { i -> relativeQuadraticTo(40f / ART, (if (i % 2 == 0) -24f else 24f) / ART, 80f / ART, 0f) }
    lineTo(560f / ART + drift, 430f / ART)
    lineTo(-160f / ART + drift, 430f / ART)
    close()
}

/** Trazos de `maquetas/akisha-poses/poses/01-Frontal.svg`; la mitad derecha es la izquierda reflejada en x=320. */
private class AluvioMascotPaths {
    private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()

    val ears = listOf(
        parse("M126 225 C99 166 108 51 132 30 C151 10 192 52 243 131 L234 229Z"),
        parse("M514 225 C541 166 532 51 508 30 C489 10 448 52 397 131 L406 229Z"),
    )
    val head = parse(
        "M126 213 Q175 157 242 128 Q320 97 398 128 Q465 157 514 213 C554 222 568 265 531 285 " +
            "C575 314 557 360 512 353 C551 409 487 450 449 425 C408 478 232 478 191 425 " +
            "C153 450 89 409 128 353 C83 360 65 314 109 285 C72 265 86 222 126 213Z"
    )
    val headEdge = parse(
        "M242 128 Q320 97 398 128 M126 213 C86 222 72 265 109 285 C65 314 83 360 128 353 " +
            "C89 409 153 450 191 425 C232 478 408 478 449 425 C487 450 551 409 512 353 " +
            "C557 360 575 314 531 285 C568 265 554 222 514 213"
    )
    val tufts = parse(
        "M153 184 Q160 154 191 151 C174 132 188 120 212 139 " +
            "M487 184 Q480 154 449 151 C466 132 452 120 428 139"
    )
    val cheeks = parse(
        "M156 323 C163 296 195 283 222 288 Q239 294 222 301 Q193 308 172 331 C160 342 152 335 156 323Z " +
            "M484 323 C477 296 445 283 418 288 Q401 294 418 301 Q447 308 468 331 C480 342 488 335 484 323Z"
    )
    val blush = parse("M179 355L192 340 M203 357L216 342 M461 355L448 340 M437 357L424 342")
    val brows = parse(
        "M212 197 C219 182 252 180 263 191 C274 202 263 211 251 208 Q238 205 224 211 C214 214 207 207 212 197Z " +
            "M428 197 C421 182 388 180 377 191 C366 202 377 211 389 208 Q402 205 416 211 C426 214 433 207 428 197Z"
    )
    val nose = parse("M296 309 C296 293 344 293 344 309 C344 318 329 331 320 331 C311 331 296 318 296 309Z")
    val tongue = parse("M331 361 C338 391 351 414 372 404 C392 394 382 372 365 356Z")
    val tongueCrease = parse("M354 365L363 380")
    val smile = parse("M264 339C269 369 305 376 320 348C335 376 371 369 376 339")
    val collar = parse("M211 407 Q198 479 236 489 Q320 517 404 489 Q442 479 429 407Z")
    val bone = parse(
        "M307 505H333C347 487 370 502 359 522C371 542 349 558 333 542H307C293 558 269 542 281 522 " +
            "C270 502 293 487 307 505Z"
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
