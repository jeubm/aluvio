package com.nuvio.app.features.party.salas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** QR encoding comes from the platform (zxing on Android). */
object SalaQr {
    var encode: ((String) -> List<BooleanArray>)? = null
}

/** The invitation as a QR code: black on white whatever the theme, so cameras can read it. */
@Composable
fun SalaQrCode(text: String, modifier: Modifier = Modifier) {
    val rows = remember(text) { SalaQr.encode?.invoke(text) } ?: return
    Canvas(modifier.widthIn(max = 220.dp).aspectRatio(1f)) {
        // Four empty modules around the code are part of the standard.
        val cell = size.width / (rows.size + 8)
        drawRect(Color.White)
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, dark ->
                if (dark) drawRect(Color.Black, Offset((x + 4) * cell, (y + 4) * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}
