package com.boufnar.cactus

import com.boufnar.cactus.data.Shortcut
import org.junit.Assert.assertEquals
import org.junit.Test

class ShortcutTest {
    @Test fun comesBackAsSaved() {
        val shortcuts = Shortcut.DEFAULTS + Shortcut("", "https://example.com/")
        assertEquals(shortcuts, Shortcut.fromText(Shortcut.toText(shortcuts)))
        assertEquals(emptyList<Shortcut>(), Shortcut.fromText(Shortcut.toText(emptyList())))
    }

    @Test fun titleCantBreakTheList() {
        val saved = Shortcut.toText(listOf(Shortcut("a\tb\nhttps://bad.example", "https://example.com/")))
        assertEquals(listOf(Shortcut("a b https://bad.example", "https://example.com/")), Shortcut.fromText(saved))
    }
}
