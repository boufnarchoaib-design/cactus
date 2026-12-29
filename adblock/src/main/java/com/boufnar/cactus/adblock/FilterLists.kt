package com.boufnar.cactus.adblock

import android.content.Context
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** The filter lists: a copy that comes with the app, and newer ones from the internet. */
class FilterLists(private val context: Context) {
    private val folder = File(context.noBackupFilesDir, "filters2")

    class Loaded(
        val rules: FilterSet,
        /** When the older of the two lists was made, in milliseconds. */
        val date: Long
    )

    fun load(): Loaded {
        // Until version 0.3 the saved lists had no rules for hiding elements
        File(context.noBackupFilesDir, "filters").deleteRecursively()
        val builder = FilterSet.Builder()
        val dates = NAMES.map { name ->
            val saved = File(folder, name)
            val savedDate = if (saved.exists()) saved.inputStream().use(::dateOf) else 0
            val bundledDate = bundled(name).use(::dateOf)
            // After an app update, the bundled copy can be the newer one
            val useSaved = savedDate > bundledDate
            (if (useSaved) saved.inputStream() else bundled(name)).use { input ->
                input.bufferedReader().forEachLine(builder::add)
            }
            if (useSaved) savedDate else bundledDate
        }
        return Loaded(builder.build(), dates.min())
    }

    private fun bundled(name: String): InputStream = context.assets.open("filters/$name")

    /** Downloads the current lists. Nothing changes unless all of them arrive complete. */
    @Throws(IOException::class)
    fun download() {
        folder.mkdirs()
        val files = NAMES.map { name -> File(folder, "$name.new").also { fetch("https://easylist.to/easylist/$name", it) } }
        for (file in files) {
            if (!file.renameTo(File(folder, file.name.removeSuffix(".new")))) throw IOException("Can't replace ${file.name}")
        }
    }

    private fun fetch(address: String, target: File) {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "Mozilla/5.0")
        try {
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            var rules = 0
            var dated = false
            target.bufferedWriter().use { output ->
                connection.inputStream.bufferedReader().forEachLine { line ->
                    val isDate = line.startsWith(VERSION)
                    if (isDate) dated = true
                    val isRule = FilterSet.isUsed(line)
                    if (isRule) rules++
                    if (isDate || isRule) output.append(line).append('\n')
                }
            }
            // A login page of a Wi-Fi network, for example, must not replace the lists
            if (!dated || rules < MIN_RULES) throw IOException("Not a filter list")
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private val NAMES = listOf("easylist.txt", "easyprivacy.txt")
        private const val VERSION = "! Version: "
        private const val MIN_RULES = 10_000

        internal fun dateOf(input: InputStream): Long {
            val line = input.bufferedReader().useLines { lines -> lines.take(20).find { it.startsWith(VERSION) } }
            val format = SimpleDateFormat("yyyyMMddHHmm", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            return format.parse(line?.removePrefix(VERSION)?.trim().orEmpty(), ParsePosition(0))?.time ?: 0
        }
    }
}
