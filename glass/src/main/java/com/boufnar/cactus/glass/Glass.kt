package com.boufnar.cactus.glass

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize

/** How much of the effect the phone can show. */
enum class GlassLevel {
    /** Only a translucent color. */
    PLAIN,
    /** Blurs what is behind. Needs Android 12. */
    BLUR,
    /** Also bends it at the edges, like a lens. Needs Android 13. */
    LENS
}

/** The best level for this phone. Phones with little memory, and those saving power, get plain glass. */
@Composable
fun rememberGlassLevel(enabled: Boolean): GlassLevel {
    val context = LocalContext.current
    val power = remember { context.getSystemService(PowerManager::class.java) }
    var saving by remember { mutableStateOf(power.isPowerSaveMode) }
    DisposableEffect(power) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                saving = power.isPowerSaveMode
            }
        }
        context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        onDispose { context.unregisterReceiver(receiver) }
    }
    val lowMemory = remember { context.getSystemService(ActivityManager::class.java).isLowRamDevice }
    return when {
        !enabled || saving || lowMemory || Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> GlassLevel.PLAIN
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> GlassLevel.BLUR
        else -> GlassLevel.LENS
    }
}

/** What lies behind the glass. */
@Stable
class Backdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var position by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) {
        // Keeps the content as one picture. Otherwise each pane of glass draws the WebView again, cut to its own
        // size, and WebView then only prepares the part of the page near the glass and leaves the rest blank.
        layer.compositingStrategy = CompositingStrategy.Offscreen
        Backdrop(layer)
    }
}

/** Marks what the glass shows. The glass itself must not be inside. */
fun Modifier.backdropSource(backdrop: Backdrop): Modifier = this
    .onGloballyPositioned { backdrop.position = it.positionInRoot() }
    .drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
    }

/** A pane of glass above [backdrop]. [color] tints it, and has to keep text readable on any page. */
@Composable
fun Modifier.glass(backdrop: Backdrop, level: GlassLevel, color: Color, corner: Dp): Modifier {
    val shape = RoundedCornerShape(corner)
    // White light on the rim can't be seen on white glass, so that gets a soft shadow
    val rim = if (color.luminance() > 0.5f) Color.Black else Color.White
    val strength = if (color.luminance() > 0.5f) 0.5f else 1f
    val highlight = Brush.verticalGradient(
        0f to rim.copy(alpha = 0.45f * strength),
        0.35f to rim.copy(alpha = 0.10f),
        1f to rim.copy(alpha = 0.22f)
    )
    val edge = border(1.dp, highlight, shape).clip(shape)
    if (level == GlassLevel.PLAIN || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return edge.drawWithCache { onDrawBehind { drawRect(color.copy(alpha = PLAIN_ALPHA)) } }
    }
    val layer = rememberGraphicsLayer()
    var position by remember { mutableStateOf(Offset.Zero) }
    return edge
        .onGloballyPositioned { position = it.positionInRoot() }
        .drawWithCache {
            val blur = blur(BLUR.toPx())
            val lens = level == GlassLevel.LENS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            layer.renderEffect = (
                if (lens) lens(blur, size.width, size.height, corner.toPx(), LENS_EDGE.toPx()) else blur
                ).asComposeRenderEffect()
            onDrawBehind {
                layer.record(size = size.toIntSize()) {
                    translate(backdrop.position.x - position.x, backdrop.position.y - position.y) {
                        drawLayer(backdrop.layer)
                    }
                }
                drawLayer(layer)
                drawRect(color.copy(alpha = GLASS_ALPHA))
            }
        }
}

private val BLUR = 14.dp
private val LENS_EDGE = 22.dp
private const val GLASS_ALPHA = 0.74f
private const val PLAIN_ALPHA = 0.94f

@RequiresApi(Build.VERSION_CODES.S)
private fun blur(radius: Float): RenderEffect =
    RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun lens(blur: RenderEffect, width: Float, height: Float, corner: Float, edge: Float): RenderEffect {
    val shader = RuntimeShader(LENS).apply {
        setFloatUniform("size", width, height)
        setFloatUniform("corner", corner)
        setFloatUniform("edge", edge)
    }
    return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"), blur)
}

/** Near the rim it shows what lies further inside, as thick glass does, and it makes colors stronger. */
private const val LENS = """
uniform shader content;
uniform float2 size;
uniform float corner;
uniform float edge;

half4 main(float2 p) {
    float2 middle = size * 0.5;
    float2 q = abs(p - middle) - middle + corner;
    float2 outside = max(q, 0.0);
    float depth = corner - length(outside) - min(max(q.x, q.y), 0.0);
    float2 direction = dot(outside, outside) > 0.0 ? normalize(outside)
        : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    float rim = clamp(1.0 - depth / edge, 0.0, 1.0);
    float2 from = p - direction * sign(p - middle) * rim * rim * edge * 1.4;
    half4 color = content.eval(clamp(from, float2(0.5), size - 0.5));
    half gray = dot(color.rgb, half3(0.213, 0.715, 0.072));
    return half4(clamp(mix(half3(gray), color.rgb, 1.5), half3(0.0), half3(color.a)), color.a);
}
"""
