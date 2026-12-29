package com.boufnar.cactus.data

/** A site on the home page. */
data class Shortcut(val title: String, val url: String) {
    companion object {
        val DEFAULTS = listOf(
            Shortcut("Google", "https://www.google.com/"),
            Shortcut("YouTube", "https://m.youtube.com/"),
            Shortcut("Wikipedia", "https://www.wikipedia.org/"),
            Shortcut("Facebook", "https://m.facebook.com/")
        )

        /** One line for each: the address, a tab and the title. */
        fun toText(shortcuts: List<Shortcut>): String =
            shortcuts.joinToString("\n") { "${it.url.clean()}\t${it.title.clean()}" }

        fun fromText(text: String): List<Shortcut> = text.lines().mapNotNull { line ->
            val url = line.substringBefore('\t')
            if (url.isEmpty()) null else Shortcut(line.substringAfter('\t', ""), url)
        }

        private fun String.clean() = replace(Regex("\\s+"), " ").trim()
    }
}

/** The picture behind the home page. */
enum class Wallpaper { DUNES, SUNSET, NIGHT, NONE }
