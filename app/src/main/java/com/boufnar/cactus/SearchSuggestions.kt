package com.boufnar.cactus

import com.boufnar.cactus.data.SearchEngine
import com.boufnar.cactus.engine.AddressInput
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException

/** Asks the search engine how a search could go on. It gets the typed text, but no cookies. */
object SearchSuggestions {
    private const val MAX_TYPED = 100
    private const val MAX_ANSWER = 64 * 1024

    /** Empty when the engine can't be reached, because the search works without this. */
    suspend fun of(engine: SearchEngine, typed: String): List<String> {
        val text = typed.trim()
        if (!isSearch(text)) return emptyList()
        return withContext(Dispatchers.IO) {
            try {
                parse(download(engine.suggestions + URLEncoder.encode(text, "UTF-8")))
            } catch (_: IOException) {
                emptyList()
            }
        }
    }

    /** Addresses are nobody's business, also while they are still being typed. */
    internal fun isSearch(text: String): Boolean =
        text.isNotEmpty() && text.length <= MAX_TYPED && "://" !in text && AddressInput.toUrl(text, "")?.let(AddressInput::isWebUrl) == false

    private fun download(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 4_000
            connection.readTimeout = 4_000
            connection.setRequestProperty("User-Agent", "Cactus-Android")
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            val answer = CharArray(MAX_ANSWER)
            var length = 0
            connection.inputStream.reader().use { reader ->
                while (length < MAX_ANSWER) {
                    val read = reader.read(answer, length, MAX_ANSWER - length)
                    if (read < 0) break
                    length += read
                }
            }
            return String(answer, 0, length)
        } finally {
            connection.disconnect()
        }
    }

    /** All engines answer with the typed text and then a list: `["cact",["cactus","cactus flower"]]`. */
    internal fun parse(answer: String): List<String> = try {
        val list = JSONArray(answer).getJSONArray(1)
        (0 until list.length()).map { list.getString(it).trim() }.filter { it.isNotEmpty() }.distinct().take(8)
    } catch (_: JSONException) {
        emptyList()
    }
}
