package com.boufnar.cactus.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The cactus grows and its flower opens, while the app loads behind it. Touches already reach the app.
 */
@Composable
fun StartAnimation(onDone: () -> Unit) {
    val tile = remember { Animatable(0f) }
    val cactus = remember { Animatable(0f) }
    val flower = remember { Animatable(0f) }
    val leaving = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        // The first frames of the app take long, and would swallow the start
        repeat(3) { withFrameNanos {} }
        launch { tile.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 500f)) }
        delay(120)
        launch { cactus.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
        delay(300)
        launch { flower.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
        delay(450)
        leaving.animateTo(1f, tween(240))
        onDone()
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - leaving.value }
            .background(if (isSystemInDarkTheme()) Color.Black else Color.White),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    scaleX = 0.5f + 0.5f * tile.value + leaving.value * 0.35f
                    scaleY = scaleX
                    alpha = tile.value.coerceIn(0f, 1f)
                }
                .size(160.dp)
                .clip(RoundedCornerShape(45.dp)),
            contentAlignment = Alignment.Center
        ) {
            val layer = Modifier.requiredSize(240.dp)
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
    }
}
