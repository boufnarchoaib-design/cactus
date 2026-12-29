package com.boufnar.cactus

import com.boufnar.cactus.data.Bookmark
import com.boufnar.cactus.engine.AddressInput
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/** The HTML file that browsers use to exchange bookmarks. Folders are not kept, because Cactus has none. */
object BookmarkFile {
    private const val MAX_BYTES = 30 * 1024 * 1024
    private const val START = "<!DOCTYPE NETSCAPE-Bookmark-file-1>"
    private val ignoreCase = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    private val link = Regex("<a\\s([^>]*)>(.*?)</a>", ignoreCase)
    private val address = Regex("(?:^|\\s)href\\s*=\\s*\"([^\"]*)\"", ignoreCase)
    private val date = Regex("(?:^|\\s)add_date\\s*=\\s*\"(\\d{1,12})\"", ignoreCase)
    private val tag = Regex("<[^>]*>")
    private val entity = Regex("&(#x[0-9a-f]{1,6}|#[0-9]{1,7}|amp|lt|gt|quot|apos|nbsp);", RegexOption.IGNORE_CASE)

    /** Reads an HTML file, or a ZIP file with one inside, such as Google Takeout makes. Null when it is neither. */
    @Throws(IOException::class)
    fun read(input: InputStream, now: Long): List<Bookmark>? {
        val bytes = input.readUpTo(MAX_BYTES)
        val isZip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZip) return parse(bytes.decodeToString(), now)
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: return null
                // The name depends on the language, so the content decides
                if (entry.isDirectory || !entry.name.endsWith(".html", ignoreCase = true)) continue
                parse(zip.readUpTo(MAX_BYTES).decodeToString(), now)?.let { return it }
            }
        }
    }

    /** Null when [html] isn't a bookmarks file. */
    fun parse(html: String, now: Long): List<Bookmark>? {
        if (!html.take(1_000).contains("NETSCAPE-Bookmark-file", ignoreCase = true)) return null
        val found = LinkedHashMap<String, Bookmark>()
        // Regex.findAll starts a new matcher for each link, and on Android each one copies the whole file
        val matcher = link.toPattern().matcher(html)
        while (matcher.find()) {
            val attributes = matcher.group(1).orEmpty()
            val url = address.find(attributes)?.groupValues?.get(1)?.let(::unescape)?.trim().orEmpty()
            if (!AddressInput.isWebUrl(url) || url in found) continue
            val added = date.find(attributes)?.groupValues?.get(1)?.toLong()?.times(1_000)
            val title = unescape(matcher.group(2).orEmpty().replace(tag, "")).trim()
            found[url] = Bookmark(url, title, added?.takeIf { it in 1..now } ?: now)
        }
        return found.values.toList()
    }

    fun write(bookmarks: List<Bookmark>): String = buildString {
        append(START).append('\n')
        append("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n")
        append("<TITLE>Bookmarks</TITLE>\n<H1>Bookmarks</H1>\n<DL><p>\n")
        for (bookmark in bookmarks) {
            append("    <DT><A HREF=\"").append(escape(bookmark.url))
            append("\" ADD_DATE=\"").append(bookmark.added / 1_000).append("\">")
            append(escape(bookmark.title.ifBlank { bookmark.url })).append("</A>\n")
        }
        append("</DL><p>\n")
    }

    private fun escape(text: String) =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun unescape(text: String) = entity.replace(text) { match ->
        val name = match.groupValues[1].lowercase()
        when (name) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            else -> {
                val code = if (name.startsWith("#x")) name.drop(2).toInt(16) else name.drop(1).toInt()
                if (Character.isValidCodePoint(code)) String(Character.toChars(code)) else match.value
            }
        }
    }

    private fun InputStream.readUpTo(limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = read(buffer)
            if (count < 0) return output.toByteArray()
            output.write(buffer, 0, count)
            if (output.size() > limit) throw IOException("File too large")
        }
    }
}
