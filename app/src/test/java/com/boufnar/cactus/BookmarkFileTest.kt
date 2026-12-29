package com.boufnar.cactus

import com.boufnar.cactus.data.Bookmark
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookmarkFileTest {
    private val now = 1_800_000_000_000
    private val chrome = """
        <!DOCTYPE NETSCAPE-Bookmark-file-1>
        <!-- This is an automatically generated file. -->
        <TITLE>Bookmarks</TITLE>
        <DL><p>
            <DT><H3 ADD_DATE="1600000000" PERSONAL_TOOLBAR_FOLDER="true">Bookmarks bar</H3>
            <DL><p>
                <DT><A HREF="https://example.com/?a=1&amp;b=2" ADD_DATE="1700000000" ICON="data:image/png;base64,AAA=">Tom &amp; J&#39;s</A>
                <DT><A HREF="javascript:alert(1)">Script</A>
                <DT><A HREF="https://example.com/?a=1&amp;b=2">Again</A>
                <DT><a href="http://مثال.example/">موقع</a>
            </DL><p>
        </DL><p>
    """.trimIndent()
    private val expected = listOf(
        Bookmark("https://example.com/?a=1&b=2", "Tom & J's", 1_700_000_000_000),
        Bookmark("http://مثال.example/", "موقع", now)
    )

    @Test fun readsHtml() = assertEquals(expected, BookmarkFile.read(chrome.byteInputStream(), now))

    @Test fun readsTakeoutZip() {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for ((name, text) in listOf("Takeout/archive_browser.html" to "<html></html>", "Takeout/Chrome/Lesezeichen.html" to chrome)) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
        assertEquals(expected, BookmarkFile.read(bytes.toByteArray().inputStream(), now))
    }

    @Test fun refusesOtherFiles() {
        assertNull(BookmarkFile.read("<html><a href=\"https://example.com\">x</a></html>".byteInputStream(), now))
        assertNull(BookmarkFile.read(ByteArray(0).inputStream(), now))
    }

    @Test fun readsWhatItWrites() {
        val bookmarks = listOf(Bookmark("https://example.com/?q=\"a\"&b", "<b>\"Hi\" &amp; bye</b>", 1_700_000_000_000))
        assertEquals(bookmarks, BookmarkFile.parse(BookmarkFile.write(bookmarks), now))
    }
}
