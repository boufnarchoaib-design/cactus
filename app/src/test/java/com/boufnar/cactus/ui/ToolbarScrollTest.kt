package com.boufnar.cactus.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolbarScrollTest {
    private val scroll = ToolbarScroll(20f)

    private fun drag(x: Float = 0f, y: Float = 0f, left: Float = 0f) {
        scroll.lists.onPostScroll(Offset(x, y), Offset(0f, left), NestedScrollSource.UserInput)
    }

    @Test
    fun hidesOnTheWayDownAndReturnsOnTheWayUp() {
        drag(y = -15f)
        assertFalse(scroll.hidden)
        drag(y = -15f)
        assertTrue(scroll.hidden)
        drag(y = 15f)
        assertTrue(scroll.hidden)
        drag(y = 15f)
        assertFalse(scroll.hidden)
    }

    @Test
    fun sidewaysScrollingChangesNothing() {
        drag(y = -15f)
        drag(x = -300f)
        assertFalse(scroll.hidden)
        drag(y = -15f)
        assertTrue(scroll.hidden)
        drag(x = 300f)
        assertTrue(scroll.hidden)
    }

    @Test
    fun pullingAtTheTopShows() {
        drag(y = -50f)
        drag(left = 1f)
        assertFalse(scroll.hidden)
    }

    @Test
    fun pagesHideAndShowAtTheTop() {
        scroll.onScroll(30, 0)
        assertTrue(scroll.hidden)
        scroll.onScroll(0, 10)
        assertFalse(scroll.hidden)
    }
}
