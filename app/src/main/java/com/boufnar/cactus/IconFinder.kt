package com.boufnar.cactus

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.URL

/** Gets the logo of a site from the site itself, for shortcuts to sites that weren't visited yet. */
object IconFinder {
    private const val GOOD_SIZE = 48
    private const val MAX_SIDE = 2048
    private const val MAX_PAGE = 256 * 1024
    private const val MAX_IMAGE = 512 * 1024
    private val link = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val attribute = Regex("([a-z-]+)\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s\"'>]+)", RegexOption.IGNORE_CASE)
    private val number = Regex("\\d+")

    /** Blocks until the site answered. Null when it has no usable logo. Sends no cookies. */
    @Throws(IOException::class)
    fun find(page: String, userAgent: String): Bitmap? {
        val (address, html) = download(page, userAgent, MAX_PAGE, whole = false)
        var best: Bitmap? = null
        for (icon in candidates(address, html.toString(Charsets.UTF_8)).take(6)) {
            val image = try {
                decode(download(icon, userAgent, MAX_IMAGE, whole = true).second)
            } catch (_: IOException) {
                null
            } ?: continue
            if (image.width >= GOOD_SIZE) return image
            if (image.width > (best?.width ?: 0)) best = image
        }
        return best
    }

    /** The logos that the page names, the largest first, and then the usual places. */
    internal fun candidates(address: String, html: String): List<String> {
        val base = try {
            URL(address)
        } catch (_: MalformedURLException) {
            return emptyList()
        }
        val named = link.findAll(html).mapNotNull { tag ->
            val values = attribute.findAll(tag.value).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim('"', '\'') }
            val kinds = values["rel"].orEmpty().lowercase().split(' ')
            val target = values["href"]?.replace("&amp;", "&") ?: return@mapNotNull null
            val touch = kinds.any { it.startsWith("apple-touch-icon") }
            if (!touch && "icon" !in kinds) return@mapNotNull null
            // Android can't read these
            if (target.substringBefore('?').endsWith(".svg", ignoreCase = true) || "svg" in values["type"].orEmpty()) return@mapNotNull null
            val size = number.find(values["sizes"].orEmpty())?.value?.toIntOrNull() ?: if (touch) 180 else 0
            target to size
        }.sortedByDescending { it.second }.map { it.first }
        return (named + "/apple-touch-icon.png" + "/favicon.ico").mapNotNull {
            try {
                URL(base, it).toString()
            } catch (_: MalformedURLException) {
                null
            }
        }.filter { it.startsWith("http") }.distinct().toList()
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 8..MAX_SIDE || bounds.outHeight !in 8..MAX_SIDE) return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    /** The address after redirects, and up to [limit] bytes. A [whole] file that is longer is refused. */
    private fun download(address: String, userAgent: String, limit: Int, whole: Boolean): Pair<String, ByteArray> {
        val connection = URL(address).openConnection() as? HttpURLConnection ?: throw IOException("Not a web address")
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("User-Agent", userAgent)
            // Without a page, the usual places are still worth a try
            if (connection.responseCode != 200) {
                if (whole) throw IOException("HTTP ${connection.responseCode}") else return address to ByteArray(0)
            }
            val bytes = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (bytes.size() < limit) {
                    val read = input.read(buffer, 0, minOf(buffer.size, limit - bytes.size()))
                    if (read < 0) break
                    bytes.write(buffer, 0, read)
                }
                if (whole && bytes.size() >= limit) throw IOException("Too large")
            }
            return connection.url.toString() to bytes.toByteArray()
        } catch (e: IllegalArgumentException) {
            throw IOException("Strange address", e)
        } finally {
            connection.disconnect()
        }
    }
}
