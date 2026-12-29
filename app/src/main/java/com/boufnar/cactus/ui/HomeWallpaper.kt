package com.boufnar.cactus.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.boufnar.cactus.data.Wallpaper

/** [dunes] go from the back to the front. */
private class Scene(val sky: List<Color>, val sun: Color, val dunes: List<Color>, val cactus: Color)

private fun scene(wallpaper: Wallpaper, dark: Boolean): Scene? = when (wallpaper) {
    Wallpaper.DUNES -> if (dark) Scene(
        listOf(Color.Black, Color(0xFF04150C), Color(0xFF0C3A21)), Color(0xFF3DDC74),
        listOf(Color(0xFF14613A), Color(0xFF0D4427), Color(0xFF072615)), Color(0xFF051C0F)
    ) else Scene(
        listOf(Color.White, Color(0xFFF0FBF3), Color(0xFFCDEFD7)), Color(0xFFFFF3B8),
        listOf(Color(0xFFAEE0BD), Color(0xFF8FD0A3), Color(0xFF74C08B)), Color(0xFF3F9A5C)
    )
    Wallpaper.SUNSET -> if (dark) Scene(
        listOf(Color.Black, Color(0xFF1B0E14), Color(0xFF6B2A1E)), Color(0xFFFF9D4D),
        listOf(Color(0xFF8A3B1D), Color(0xFF572212), Color(0xFF2B110B)), Color(0xFF1C0A07)
    ) else Scene(
        listOf(Color.White, Color(0xFFFFF4EC), Color(0xFFFFD9BD)), Color(0xFFFFB46B),
        listOf(Color(0xFFF7C49C), Color(0xFFEFAE80), Color(0xFFE39A69)), Color(0xFFB5683B)
    )
    Wallpaper.NIGHT -> if (dark) Scene(
        listOf(Color.Black, Color(0xFF070B1C), Color(0xFF1B2A5C)), Color(0xFFE3E9FF),
        listOf(Color(0xFF253A78), Color(0xFF172450), Color(0xFF0B1229)), Color(0xFF070B1A)
    ) else Scene(
        listOf(Color.White, Color(0xFFF1F4FF), Color(0xFFCBD7FA)), Color.White,
        listOf(Color(0xFFB2C3F2), Color(0xFF99AEE8), Color(0xFF8299DB)), Color(0xFF5169B0)
    )
    Wallpaper.NONE -> null
}

/** A desert, drawn low enough to leave the search box and the shortcuts on a calm sky. */
@Composable
fun HomeWallpaper(wallpaper: Wallpaper, modifier: Modifier) {
    val scene = scene(wallpaper, isSystemInDarkTheme()) ?: return
    Spacer(modifier.drawWithCache {
        val width = size.width
        val height = size.height
        val sky = Brush.verticalGradient(0f to scene.sky[0], 0.4f to scene.sky[1], 0.85f to scene.sky[2])
        val sunAt = Offset(width * 0.74f, height * 0.7f)
        val sunSize = minOf(width, height) * 0.09f
        val glow = Brush.radialGradient(listOf(scene.sun.copy(alpha = 0.35f), Color.Transparent), sunAt, sunSize * 4)
        val dunes = listOf(
            dune(size, 0.76f, 0.70f, 0.80f, 0.74f),
            dune(size, 0.80f, 0.86f, 0.73f, 0.79f),
            dune(size, 0.90f, 0.82f, 0.92f, 0.85f)
        )
        val shades = scene.dunes.map { Brush.verticalGradient(listOf(it, scene.dunes.last()), height * 0.7f, height) }
        onDrawBehind {
            drawRect(sky)
            drawCircle(glow, sunSize * 4, sunAt)
            drawCircle(scene.sun, sunSize, sunAt)
            drawPath(dunes[0], shades[0])
            cactus(scene.cactus.copy(alpha = 0.7f), Offset(width * 0.86f, height * 0.785f), height * 0.05f)
            drawPath(dunes[1], shades[1])
            cactus(scene.cactus, Offset(width * 0.17f, height * 0.865f), height * 0.11f)
            drawPath(dunes[2], shades[2])
        }
    })
}

/** A hill that starts at [left] and ends at [right], as parts of the height. The others bend it. */
private fun dune(size: Size, left: Float, firstBend: Float, secondBend: Float, right: Float) = Path().apply {
    moveTo(0f, size.height * left)
    cubicTo(
        size.width * 0.33f, size.height * firstBend, size.width * 0.66f, size.height * secondBend,
        size.width, size.height * right
    )
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** Stands on [foot]. */
private fun DrawScope.cactus(color: Color, foot: Offset, tall: Float) {
    val trunk = tall * 0.2f
    val arm = tall * 0.13f
    fun line(fromX: Float, fromY: Float, toX: Float, toY: Float, width: Float) = drawLine(
        color, Offset(foot.x + fromX * tall, foot.y - fromY * tall), Offset(foot.x + toX * tall, foot.y - toY * tall),
        width, StrokeCap.Round
    )
    line(0f, 0f, 0f, 0.9f, trunk)
    line(0f, 0.35f, -0.28f, 0.35f, arm)
    line(-0.28f, 0.35f, -0.28f, 0.62f, arm)
    line(0f, 0.48f, 0.28f, 0.48f, arm)
    line(0.28f, 0.48f, 0.28f, 0.75f, arm)
}
