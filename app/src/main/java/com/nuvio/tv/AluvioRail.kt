package com.nuvio.tv

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import com.nuvio.tv.domain.model.SidebarGlass
import com.nuvio.tv.ui.components.ProfileAvatarCircle
import com.nuvio.tv.ui.navigation.Screen
import com.nuvio.tv.ui.theme.NuvioTheme
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** Width of the open strip. */
internal val RailWidth = 72.dp

/** How far the page moves aside; the rest of the strip sits over the page's own left margin. */
internal val RailContentShift = 52.dp

private val ButtonSize = 36.dp

/**
 * Curves whatever is behind the strip next to its right edge, tints it and adds the rim light.
 * The other three sides are off screen, so one edge is all there is to draw.
 */
private const val RailGlassShader = """
uniform shader backdrop;
uniform float2 resolution;
uniform float density;
uniform float3 tint;
uniform float tintAmount;

half4 main(float2 position) {
    float depth = resolution.x - position.x;
    float coverage = clamp(depth / density + 0.5, 0.0, 1.0);
    float bend = clamp(1.0 - depth / (18.0 * density), 0.0, 1.0);
    half3 color = backdrop.eval(position - float2(20.0 * density * bend * bend, 0.0)).rgb;
    color = mix(color, half3(tint), tintAmount) + half3(0.04);
    float rim = clamp(1.0 - abs(depth - density) / density, 0.0, 1.0);
    color += (half3(1.0) - color) * rim * 0.45;
    return half4(clamp(color, 0.0, 1.0) * coverage, coverage);
}
"""

/** A tab on the screen edge: the only trace of the menu while it is closed. */
@Composable
internal fun AluvioRailTab(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(width = 5.dp, height = 84.dp)
            .background(Color.White.copy(alpha = 0.28f), RoundedCornerShape(topEnd = 5.dp, bottomEnd = 5.dp))
    )
}

@Composable
internal fun AluvioRail(
    drawerItems: List<DrawerItem>,
    selectedDrawerRoute: String?,
    focusEnabled: Boolean,
    glass: SidebarGlass,
    hazeState: HazeState,
    drawerItemFocusRequesters: Map<String, FocusRequester>,
    profileFocusRequester: FocusRequester,
    onDrawerItemFocused: (Int) -> Unit,
    onDrawerItemClick: (String) -> Unit,
    activeProfileName: String,
    activeProfileColorHex: String,
    activeProfileAvatarImageUrl: String?,
    showProfileSelector: Boolean,
    onSwitchProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.width(RailWidth).fillMaxHeight()) {
        RailBackdrop(glass, hazeState, Modifier.fillMaxSize())
        Column(
            modifier = Modifier.fillMaxSize().padding(top = 20.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showProfileSelector && activeProfileName.isNotEmpty()) {
                RailButton(
                    label = activeProfileName,
                    selected = false,
                    focusEnabled = focusEnabled,
                    onFocused = { onDrawerItemFocused(drawerItems.size) },
                    onClick = onSwitchProfile,
                    modifier = Modifier.focusRequester(profileFocusRequester),
                ) {
                    ProfileAvatarCircle(
                        name = activeProfileName,
                        colorHex = activeProfileColorHex,
                        size = 26.dp,
                        avatarImageUrl = activeProfileAvatarImageUrl,
                        imageCrossfade = false,
                    )
                }
            } else {
                Box(Modifier.size(34.dp).clip(CircleShape)) {
                    // The mark sits inside a square with a dark margin; scaling crops it away.
                    Image(painterResource(R.drawable.app_logo_mark), null, Modifier.fillMaxSize().scale(1.42f))
                }
            }
            val groups = railGroups(drawerItems)
            groups.forEachIndexed { groupIndex, group ->
                if (group.isEmpty()) return@forEachIndexed
                if (groupIndex == groups.lastIndex) Spacer(Modifier.weight(1f)) else Spacer(Modifier.height(14.dp))
                RailDrop {
                    group.forEach { item ->
                        val index = drawerItems.indexOf(item)
                        val selected = item.route == selectedDrawerRoute
                        RailButton(
                            label = item.label,
                            selected = selected,
                            focusEnabled = focusEnabled,
                            onFocused = { onDrawerItemFocused(index) },
                            onClick = { onDrawerItemClick(item.route) },
                            modifier = Modifier.focusRequester(drawerItemFocusRequesters.getValue(item.route)),
                        ) { tint ->
                            DrawerItemIcon(item.iconRes, item.icon, Modifier.size(18.dp), tint)
                        }
                    }
                }
            }
        }
    }
}

/** Three drops of glass: browsing, watching and listening, settings. Up and down follow this order. */
internal fun railGroups(items: List<DrawerItem>): List<List<DrawerItem>> {
    val watching = setOf(Screen.Videos.route, Screen.Music.route, Screen.Calendar.route)
    return listOf(
        items.filter { it.route !in watching && it.route != Screen.Settings.route },
        items.filter { it.route in watching },
        items.filter { it.route == Screen.Settings.route },
    )
}

@Composable
private fun RailBackdrop(glass: SidebarGlass, hazeState: HazeState, modifier: Modifier) {
    val base = NuvioTheme.colors.Background
    val tint = if (glass == SidebarGlass.LIGHT) Color(0xFF8A8894) else Color(0xFF140E1C)
    val tintAmount = if (glass == SidebarGlass.LIGHT) 0.28f else 0.42f
    if (glass == SidebarGlass.NONE) {
        Box(modifier.background(NuvioTheme.colors.BackgroundElevated))
        return
    }
    val blurred = Modifier.hazeEffect(state = hazeState) {
        blurRadius = 8.dp
        inputScale = HazeInputScale.Fixed(0.33f)
        backgroundColor = base
        tints = listOf(HazeTint(Color.Transparent))
        noiseFactor = 0f
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        RefractedRail(tint, tintAmount, blurred, modifier)
    } else {
        // No runtime shaders before Android 13: blur, tint and a plain edge.
        Box(
            modifier.then(blurred).drawWithContent {
                drawContent()
                drawRect(tint.copy(alpha = tintAmount))
                val edge = 1.dp.toPx()
                drawRect(Color.White.copy(alpha = 0.3f), Offset(size.width - edge, 0f), Size(edge, size.height))
            }
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun RefractedRail(tint: Color, tintAmount: Float, blurred: Modifier, modifier: Modifier) {
    val shader = remember { RuntimeShader(RailGlassShader) }
    Box(
        modifier
            .graphicsLayer {
                shader.setFloatUniform("resolution", size.width, size.height)
                shader.setFloatUniform("density", density)
                shader.setFloatUniform("tint", tint.red, tint.green, tint.blue)
                shader.setFloatUniform("tintAmount", tintAmount)
                renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "backdrop").asComposeRenderEffect()
            }
            .then(blurred)
    )
}

@Composable
private fun RailDrop(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(percent = 50)
    Column(
        modifier = Modifier
            .background(Color.White.copy(alpha = 0.05f), shape)
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(0.34f), Color.White.copy(0.08f))), shape)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) { content() }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RailButton(
    label: String,
    selected: Boolean,
    focusEnabled: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Color) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val accent = NuvioTheme.colors.Secondary
    // Filled is where the remote is; a ring is where the app is.
    val background = if (focused) accent else Color.Transparent
    Card(
        onClick = onClick,
        modifier = modifier
            .size(ButtonSize)
            .onFocusChanged {
                focused = it.hasFocus
                if (it.hasFocus) onFocused()
            }
            .focusProperties { canFocus = focusEnabled },
        shape = CardDefaults.shape(shape = CircleShape),
        colors = CardDefaults.colors(containerColor = background, focusedContainerColor = background),
        border = CardDefaults.border(
            border = if (selected) androidx.tv.material3.Border(BorderStroke(2.dp, accent), shape = CircleShape) else androidx.tv.material3.Border.None,
            focusedBorder = androidx.tv.material3.Border.None,
        ),
        scale = CardDefaults.scale(focusedScale = 1.08f),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().semantics {
                contentDescription = label
                role = Role.Tab
                this.selected = selected
            },
            contentAlignment = Alignment.Center,
        ) {
            // OnSecondary keeps the icon readable when the theme colour is very light.
            content(if (focused) NuvioTheme.colors.OnSecondary else Color.White)
        }
    }
}
