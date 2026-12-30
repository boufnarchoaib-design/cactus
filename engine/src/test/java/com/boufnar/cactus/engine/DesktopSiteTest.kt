package com.boufnar.cactus.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopSiteTest {
    @Test fun leavesOutThePhone() = assertEquals(
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/159.0.0.0 Safari/537.36",
        desktopUserAgent(
            "Mozilla/5.0 (Linux; Android 14; RMX3630 Build/UP1A.1; wv) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Version/4.0 Chrome/159.0.0.0 Mobile Safari/537.36"
        )
    )
}
