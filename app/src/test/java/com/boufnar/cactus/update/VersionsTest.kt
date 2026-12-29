package com.boufnar.cactus.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {
    @Test fun comparesNumbers() {
        assertTrue(Versions.isNewer("0.4.1", "0.4.0"))
        assertTrue(Versions.isNewer("v0.10.0", "0.9.9"))
        assertTrue(Versions.isNewer("1.0", "0.9.9"))
        assertFalse(Versions.isNewer("0.4.0", "0.4.0"))
        assertFalse(Versions.isNewer("0.4", "0.4.0"))
        assertFalse(Versions.isNewer("0.3.9", "0.4.0"))
    }

    @Test fun ignoresWhatItCantRead() {
        assertFalse(Versions.isNewer("latest", "0.4.0"))
        assertFalse(Versions.isNewer("", "0.4.0"))
        assertTrue(Versions.isNewer("0.5.0", "0.4.0-debug"))
    }
}
