package com.boufnar.cactus.ui

import com.boufnar.cactus.engine.TabGroup
import com.boufnar.cactus.engine.TabInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class TabSwipeTest {
    private val groups = listOf(TabGroup(7, "Work", 0))
    private val tabs = listOf(
        TabInfo(1), TabInfo(2, groupId = 7), TabInfo(3), TabInfo(4, groupId = 7), TabInfo(5, isPrivate = true), TabInfo(6)
    )

    private fun beside(id: Long, step: Int) = tabBeside(tabs, groups, tabs.first { it.id == id }, step)?.id

    @Test fun followsTheOrderOfTheTabsScreen() {
        assertEquals(2L, beside(1, 1))
        assertEquals(4L, beside(2, 1))
        assertEquals(3L, beside(4, 1))
        assertEquals(4L, beside(3, -1))
    }

    @Test fun neverMixesPrivateTabsWithOthers() {
        assertEquals(6L, beside(3, 1))
        assertEquals(null, beside(5, 1))
        assertEquals(null, beside(5, -1))
    }

    @Test fun stopsAtTheEnds() {
        assertEquals(null, beside(1, -1))
        assertEquals(null, beside(6, 1))
    }

    @Test fun needsAFarOrFastSwipe() {
        assertEquals(0, swipeStep(-0.1f, false, 0f))
        assertEquals(1, swipeStep(-0.4f, false, 0f))
        assertEquals(-1, swipeStep(0.4f, false, 0f))
        assertEquals(1, swipeStep(-0.1f, true, -3000f))
        assertEquals(0, swipeStep(-0.4f, true, 3000f))
    }
}
