package com.boufnar.cactus.engine

import android.app.DownloadManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadRetriesTest {
    @Test
    fun brokenConnectionsStartAgain() {
        assertTrue(DownloadRetries.shouldRestart(DownloadManager.ERROR_CANNOT_RESUME, 0))
        assertTrue(DownloadRetries.shouldRestart(DownloadManager.ERROR_HTTP_DATA_ERROR, 2))
    }

    @Test
    fun stopsAfterAFewTimes() = assertFalse(DownloadRetries.shouldRestart(DownloadManager.ERROR_CANNOT_RESUME, 3))

    @Test
    fun refusedLinksAndFullPhonesDoNot() {
        assertFalse(DownloadRetries.shouldRestart(403, 0))
        assertFalse(DownloadRetries.shouldRestart(DownloadManager.ERROR_INSUFFICIENT_SPACE, 0))
    }
}
