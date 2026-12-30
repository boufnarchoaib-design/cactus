package com.boufnar.cactus.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageFilesTest {
    private fun read(url: String) = readDataUrl(url)?.let { (type, bytes) -> type to String(bytes) }

    @Test
    fun readsDataUrls() {
        assertEquals("text/plain" to "Hello, World!", read("data:,Hello%2C%20World!"))
        assertEquals("text/csv" to "a,b\n1,é", read("data:text/csv;charset=utf-8,a,b%0A1,é"))
        assertEquals("text/plain" to "Hello", read("data:text/plain;base64,SGVsbG8="))
        assertEquals("text/plain" to "Hello", read("DATA:text/plain;BASE64,SGVsbG8"))
        assertEquals("text/plain" to "Hello", read("data:text/plain;base64,SGVs%0AbG8%3D"))
        assertEquals("text/plain" to "100% %zz", read("data:,100% %zz"))
    }

    @Test
    fun refusesBrokenDataUrls() {
        assertNull(read("data:text/plain;base64"))
        assertNull(read("data:text/plain;base64,***"))
        assertNull(read("https://example.com/,a"))
    }

    @Test
    fun findsTheSiteOfABlob() {
        assertEquals("https://example.com", blobOrigin("blob:https://example.com/0f-1"))
        assertEquals("http://localhost:8000", blobOrigin("blob:http://localhost:8000/0f-1"))
        assertEquals("null", blobOrigin("blob:null/0f-1"))
    }

    @Test
    fun makesNamesSafe() {
        assertEquals("report.pdf", safeFileName("report.pdf", "pdf"))
        assertEquals("report.csv", safeFileName("report", "csv"))
        assertEquals("_.._etc_passwd", safeFileName("/../etc/passwd", null))
        assertEquals("download.png", safeFileName("", "png"))
        assertEquals("download", safeFileName("..", null))
        assertEquals("photo_gpj.apk", safeFileName("photo\u202Egpj.apk", "apk"))
        assertEquals(104, safeFileName("a".repeat(500) + ".txt", null).length)
    }
}
