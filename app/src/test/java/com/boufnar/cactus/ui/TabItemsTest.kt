package com.boufnar.cactus.ui

import com.boufnar.cactus.engine.TabGroup
import com.boufnar.cactus.engine.TabInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class TabItemsTest {
    private val group = TabGroup(7, "Work", 0)
    private val tabs = listOf(TabInfo(1), TabInfo(2, groupId = 7), TabInfo(3), TabInfo(4, groupId = 7), TabInfo(5, groupId = 99))

    private fun ids(open: Set<Long>) = tabItems(tabs, listOf(group), open).map { it.tab?.id }

    @Test fun closedGroupIsOneRow() = assertEquals(listOf(1L, null, 3L, 5L), ids(emptySet()))

    @Test fun openGroupKeepsItsTabsTogether() = assertEquals(listOf(1L, null, 2L, 4L, 3L, 5L), ids(setOf(7)))
}
