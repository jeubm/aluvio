package com.nuvio.app.features.regalo

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.RegaloPalette
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.launch_symbol
import org.jetbrains.compose.resources.painterResource

/** An envelope that opens into a letter, over everything, until it is closed once. */
@Composable
internal fun RegaloOverlay(modifier: Modifier = Modifier) {
    var content by remember { mutableStateOf(Regalo.load()) }
    val regalo = content ?: return
    var opened by rememberSaveable { mutableStateOf(false) }
    fun close() {
        Regalo.markSeen()
        content = null
    }
    PlatformBackHandler(enabled = true) { if (opened) close() }
    Box(
        modifier
            .pointerInput(Unit) { detectTapGestures { } }
            .background(Brush.linearGradient(RegaloPalette.background))
            .safeDrawingPadding(),
    ) {
        Crossfade(opened) { showLetter ->
            if (showLetter) Letter(regalo, onClose = ::close) else Envelope(onOpen = { opened = true })
        }
    }
}

@Composable
private fun Envelope(onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(280.dp, 180.dp).clip(RoundedCornerShape(14.dp)).background(RegaloPalette.paper)
                .clickable(role = Role.Button, onClickLabel = "Abrir el sobre", onClick = onOpen),
        ) {
            Canvas(Modifier.fillMaxWidth().height(100.dp)) {
                val flap = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width / 2, size.height)
                    close()
                }
                drawPath(flap, RegaloPalette.flap)
            }
            Dog(Modifier.align(Alignment.Center).padding(top = 12.dp).size(88.dp), "Abrir el sobre")
        }
        Text("Tienes algo", style = MaterialTheme.typography.headlineMedium, color = RegaloPalette.ink)
        Text("Toca la perrita para abrirlo", style = MaterialTheme.typography.bodyMedium, color = RegaloPalette.muted)
    }
}

@Composable
private fun Letter(regalo: RegaloContent, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.07f)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(regalo.date, style = MaterialTheme.typography.bodySmall, color = RegaloPalette.muted)
            Text(regalo.title, style = MaterialTheme.typography.headlineMedium, color = RegaloPalette.ink)
            AsyncImage(
                model = regalo.photo,
                contentDescription = "Nuestra foto",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)),
            )
            Text(
                regalo.words,
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                textAlign = TextAlign.Center,
                color = RegaloPalette.ink,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dog(Modifier.size(52.dp), null)
                Text(regalo.signature, Modifier.padding(start = 8.dp), fontStyle = FontStyle.Italic, color = RegaloPalette.ink)
            }
        }
        Button(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = RegaloPalette.ink, contentColor = RegaloPalette.night),
        ) { Text("Abrir Aluvio") }
    }
}

@Composable
private fun Dog(modifier: Modifier, description: String?) {
    Image(painterResource(Res.drawable.launch_symbol), description, modifier.clip(CircleShape), contentScale = ContentScale.Crop)
}
