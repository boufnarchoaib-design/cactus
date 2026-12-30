package com.boufnar.cactus.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    @Test
    fun everyAccentCanBeRead() {
        val backgrounds = listOf(Color.White, Color.Black, Color(0xFFE8E8E8), Color(0xFF272727), Color(0xFF808080))
        for (hue in 0 until 360 step 15) for (light in listOf(0f, 0.1f, 0.5f, 0.9f, 1f)) for (background in backgrounds) {
            val color = Color.hsv(hue.toFloat(), 1f, light)
            assertTrue("$hue $light", contrast(readable(color, background, 4.5f), background) >= 4.5f)
        }
    }

    @Test
    fun keepsColorsThatAreFine() = assertEquals(Color.Blue, readable(Color.Blue, Color.White, 4.5f))
}
