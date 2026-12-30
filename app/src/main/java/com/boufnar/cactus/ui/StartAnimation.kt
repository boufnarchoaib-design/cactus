package com.boufnar.cactus.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.boufnar.cactus.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ICON = 88.dp
private val GAP = 16.dp

/**
 * The cactus grows on the right and slides to the left, and leaves the name of the app behind it.
 * The app loads meanwhile, and touches already reach it.
 */
@Composable
fun StartAnimation(onDone: () -> Unit) {
    val tile = remember { Animatable(0f) }
    val cactus = remember { Animatable(0f) }
    val slide = remember { Animatable(0f) }
    val flower = remember { Animatable(0f) }
    val leaving = remember { Animatable(0f) }
    var nameWidth by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val dark = isSystemInDarkTheme()
    LaunchedEffect(Unit) {
        // The first frames of the app take long, and would swallow the start
        repeat(3) { withFrameNanos {} }
        launch { tile.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 500f)) }
        delay(100)
        launch { cactus.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
        delay(250)
        slide.animateTo(1f, tween(550, easing = FastOutSlowInEasing))
        launch { flower.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
        delay(450)
        leaving.animateTo(1f, tween(240))
        onDone()
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - leaving.value }
            .background(if (dark) Color.Black else Color.White)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center
    ) {
        // The name is always written from left to right
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                Modifier.graphicsLayer {
                    scaleX = 1f + leaving.value * 0.15f
                    scaleY = scaleX
                },
                horizontalArrangement = Arrangement.spacedBy(GAP),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .zIndex(1f)
                        .graphicsLayer {
                            translationX = (1f - slide.value) * (nameWidth + GAP.toPx())
                            scaleX = 0.5f + 0.5f * tile.value
                            scaleY = scaleX
                            alpha = tile.value.coerceIn(0f, 1f)
                        }
                        .size(ICON)
                        .clip(RoundedCornerShape(ICON * 0.28f)),
                    contentAlignment = Alignment.Center
                ) {
                    // The outer third of the pictures is cut off, as launchers do
                    val layer = Modifier.requiredSize(ICON * 1.5f)
                    Image(painterResource(R.drawable.ic_launcher_background), null, layer)
                    Image(painterResource(R.drawable.start_cactus), null, layer.graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 78f / 108f)
                        scaleY = cactus.value
                        // Thin at first, and wider while it bounces down
                        scaleX = 0.5f + 0.5f * cactus.value.coerceAtMost(1f) - (cactus.value - 1f).coerceAtLeast(0f)
                        alpha = if (cactus.value > 0f) 1f else 0f
                    })
                    Image(painterResource(R.drawable.start_flower), null, layer.graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 31f / 108f)
                        scaleX = flower.value
                        scaleY = flower.value
                        rotationZ = (1f - flower.value) * -120f
                    })
                }
                Text(
                    stringResource(R.string.app_name),
                    Modifier
                        .onSizeChanged { nameWidth = it.width }
                        .drawWithContent {
                            // The icon isn't there yet to cover the end of the name
                            if (slide.value == 0f) return@drawWithContent
                            // Only what the middle of the icon has passed
                            val edge = (1f - slide.value) * (size.width + GAP.toPx()) - GAP.toPx() - ICON.toPx() / 2
                            clipRect(left = edge.coerceIn(0f, size.width)) { this@drawWithContent.drawContent() }
                        },
                    color = if (dark) Color.White else Color.Black,
                    // In dp, because the name has to fit next to the icon with any font size
                    fontSize = with(density) { 50.dp.toSp() },
                    fontWeight = FontWeight.SemiBold,
                    softWrap = false,
                    maxLines = 1
                )
            }
        }
    }
}
