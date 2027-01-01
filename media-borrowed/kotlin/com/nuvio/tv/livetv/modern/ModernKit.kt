// Only what YouTube and Music use, taken from NuvioPlusIPTV (GPL-3.0).
package com.nuvio.tv.livetv.modern

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.R
import com.nuvio.tv.livetv.ui.LiveText
import com.nuvio.tv.ui.theme.NuvioTheme


/*
 * The shared pieces of the Modern Interface (Settings > Live TV > Look).
 * Everything here is flat colour and static drawing: no blur, nothing that animates by itself.
 * With Modern Interface off, none of these change anything.
 */

/** The Modern Interface's extra settings, copied in from LiveTvSettings by MainActivity. */
internal object ModernPrefs {
    /**
     * "smooth" (focus scale and fades) or "light" (fades only). Not a setting: chosen by the device,
     * lighter on low-memory boxes so the redesign stays quick there.
     */
    var motion by mutableStateOf("smooth")

    /** Low-memory device (same test as seek previews); set once from MainActivity. */
    var lowMemory = false

    fun detectLowMemory(context: android.content.Context) {
        val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        lowMemory = am == null || am.isLowRamDevice || am.memoryClass <= 192
        motion = if (lowMemory) "light" else "smooth"
    }
    var cardGradient by mutableStateOf(true)
    /** The full screen info bar style: "fade", "panel" or "full". */
    var fullBar by mutableStateOf("fade")
    /** Live TV › Bar darkness, for the NuTube player's bar and pop-ups ("standard", "darker" or "solid"). */
    var barGlass by mutableStateOf("darker")
    var flags by mutableStateOf(true)
    /** Interface size (accessibility): "compact", "default", "large" or "xlarge". */
    var size by mutableStateOf("default")
    /** How much the redesigned Live TV and Sports are enlarged (1 = the design's own size). */
    val sizeFactor: Float get() = when (size) { "compact" -> 0.9f; "large" -> 1.14f; "xlarge" -> 1.3f; else -> 1f }

    val animationsOn: Boolean get() = motion != "off"
    val scaleOn: Boolean get() = motion == "smooth"

}
