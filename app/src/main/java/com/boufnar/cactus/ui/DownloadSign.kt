package com.boufnar.cactus.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.DownloadProgress
import com.boufnar.cactus.R
import com.boufnar.cactus.engine.DownloadItem.Status
import com.boufnar.cactus.glass.Springs
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Drops in from the middle of the screen when a download starts, fills up, and ends with a check mark.
 * [progress] is null when nothing is downloading.
 */
@Composable
fun DownloadBubble(progress: DownloadProgress?, glass: @Composable Modifier.() -> Modifier, onClick: () -> Unit, modifier: Modifier) {
    // Still needed while it leaves
    var shown by remember { mutableStateOf(progress) }
    if (progress != null) shown = progress
    val arrival = remember { Animatable(0f) }
    LaunchedEffect(progress == null) {
        if (progress != null) {
            arrival.animateTo(1f, Springs.lively())
        } else {
            arrival.animateTo(0f, Springs.calm())
            shown = null
        }
    }
    val current = shown ?: return
    val leaving = progress == null
    val text = stringResource(
        when (current.status) {
            Status.DONE -> R.string.download_done
            Status.FAILED -> R.string.download_failed_text
            Status.WAITING -> R.string.download_waiting_text
            else -> R.string.downloading
        }
    )
    val bounce = remember { Animatable(1f) }
    LaunchedEffect(current.status) {
        if (current.status != Status.DONE) return@LaunchedEffect
        bounce.animateTo(1.18f, tween(130))
        bounce.animateTo(1f, Springs.lively())
    }
    Box(
        modifier
            .graphicsLayer {
                val away = 1f - arrival.value
                if (!leaving) {
                    translationX = -110.dp.toPx() * away
                    translationY = -260.dp.toPx() * away
                }
                val size = (if (leaving) arrival.value else 1f + away * 0.8f) * bounce.value
                scaleX = size
                scaleY = size
                alpha = (arrival.value * 2.5f).coerceIn(0f, 1f)
            }
            .size(60.dp)
            .glass()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = text
                liveRegion = LiveRegionMode.Polite
            },
        contentAlignment = Alignment.Center
    ) { DownloadSign(current.status, current.part, Modifier.size(46.dp)) }
}

/** The wavy progress line of newer Android versions. [part] is null when the size isn't known. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WavyLine(part: Float?, modifier: Modifier) {
    if (part == null) {
        LinearWavyProgressIndicator(modifier)
        return
    }
    val shown by animateFloatAsState(part, Springs.calm(), label = "part")
    // Stays wavy to the end. By default, it is flat at the start and at the end.
    LinearWavyProgressIndicator({ shown }, modifier, amplitude = { 1f })
}

/**
 * A wavy ring, as in newer Android versions, that fills around an arrow and turns smooth at the end.
 * [part] goes from 0 to 1, and is null when the size isn't known.
 * Without [ring], there is only the arrow until the download ends.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DownloadSign(status: Status, part: Float?, modifier: Modifier, ring: Boolean = true) {
    val running = status == Status.RUNNING || status == Status.WAITING
    val done = status == Status.DONE
    val colors = MaterialTheme.colorScheme
    val color = when (status) {
        Status.FAILED -> colors.error
        // Gray while it stands still
        Status.WAITING -> colors.onSurfaceVariant
        else -> colors.primary
    }
    val filled by animateFloatAsState(if (running) part ?: 0f else 1f, Springs.calm(), label = "filled")
    // Files that were finished before show their mark at once
    val mark = remember { Animatable(if (running) 0f else 1f) }
    LaunchedEffect(running) { mark.animateTo(if (running) 0f else 1f, tween(320)) }
    // Only runs while it is needed, because it keeps the screen drawing
    val time = if (status == Status.RUNNING) {
        rememberInfiniteTransition(label = "download").animateFloat(
            0f, 1f, infiniteRepeatable(tween(1_100, easing = LinearEasing), RepeatMode.Restart), label = "time"
        )
    } else null
    // Files that were finished before get a plain ring, which is cheaper to draw
    val wavy = remember { running && ring }
    val track = lerp(colors.outlineVariant, color, 0.15f)
    Box(modifier) {
        if (wavy) {
            if (status == Status.RUNNING && part == null) CircularWavyProgressIndicator(Modifier.fillMaxSize(), color, track)
            else CircularWavyProgressIndicator(
                { filled }, Modifier.fillMaxSize(), color, track, amplitude = { if (running) 1f else 0f }
            )
        }
        Spacer(Modifier.fillMaxSize().drawBehind {
            val now = time?.value ?: 0f
            val line = size.minDimension * 0.075f
            if (!wavy && !running) drawCircle(color, (size.minDimension - line) / 2, style = Stroke(line))
            if (mark.value < 1f) arrow(if (time == null) 0f else now, color.copy(alpha = 1f - mark.value), line)
            if (mark.value > 0f) if (done) check(mark.value, color, line) else cross(mark.value, color, line)
        })
    }
}

/** Falls through again and again. At 0 it is in the middle. */
private fun DrawScope.arrow(time: Float, color: Color, line: Float) {
    val tall = size.height * 0.34f
    val space = size.height * 0.52f
    // Slow in the middle, fast at the ends
    val shift = (time - sin(time * 2 * PI.toFloat()) / (2 * PI.toFloat()) * -0.9f).let { if (it > 0.5f) it - 1f else it } * 2 * space * 0.9f
    val x = size.width / 2
    val y = size.height / 2 + shift
    // Fades out before it reaches the edge. Drawn as one path, so that crossing lines don't show while it fades.
    val seen = (1f - abs(shift) / (space / 2)).coerceIn(0f, 1f)
    val shape = Path().apply {
        moveTo(x, y - tall / 2)
        lineTo(x, y + tall / 2)
        moveTo(x - tall * 0.4f, y + tall * 0.1f)
        lineTo(x, y + tall / 2)
        lineTo(x + tall * 0.4f, y + tall * 0.1f)
    }
    drawPath(shape, color, alpha = seen, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Draws itself from the left to the right. */
private fun DrawScope.check(part: Float, color: Color, line: Float) {
    val left = Offset(size.width * 0.32f, size.height * 0.52f)
    val low = Offset(size.width * 0.45f, size.height * 0.64f)
    val right = Offset(size.width * 0.69f, size.height * 0.38f)
    val first = (part / 0.35f).coerceIn(0f, 1f)
    val second = ((part - 0.35f) / 0.65f).coerceIn(0f, 1f)
    drawLine(color, left, left + (low - left) * first, line * 1.2f, StrokeCap.Round)
    if (second > 0f) drawLine(color, low, low + (right - low) * second, line * 1.2f, StrokeCap.Round)
}

private fun DrawScope.cross(part: Float, color: Color, line: Float) {
    val reach = size.minDimension * 0.15f * part
    drawLine(color, center - Offset(reach, reach), center + Offset(reach, reach), line * 1.2f, StrokeCap.Round)
    drawLine(color, center + Offset(-reach, reach), center + Offset(reach, -reach), line * 1.2f, StrokeCap.Round)
}
