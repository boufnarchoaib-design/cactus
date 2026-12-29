package com.boufnar.cactus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiteIconsTest {
    @Test fun versionsOfASiteShareALogo() {
        assertEquals("youtube.com", SiteIcons.siteKey("m.youtube.com"))
        assertEquals("youtube.com", SiteIcons.siteKey("WWW.YouTube.com"))
        assertEquals("news.example.com", SiteIcons.siteKey("news.example.com"))
        assertEquals("m.com", SiteIcons.siteKey("m.com"))
    }

    @Test fun refusesUnsafeNames() {
        for (host in listOf(null, "", "..", "../x", "a/b", "[::1]")) assertNull(SiteIcons.siteKey(host))
    }
}
