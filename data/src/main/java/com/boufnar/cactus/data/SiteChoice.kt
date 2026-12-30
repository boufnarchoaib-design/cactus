package com.boufnar.cactus.data

/** Whether [site] may use [permission], as the user decided. */
data class SiteChoice(val site: String, val permission: String, val allowed: Boolean) {
    internal fun toText() = "${if (allowed) "allow" else "refuse"} $permission $site"

    internal companion object {
        fun fromText(text: String): SiteChoice? {
            val parts = text.split(' ', limit = 3)
            return if (parts.size < 3) null else SiteChoice(parts[2], parts[1], parts[0] == "allow")
        }
    }
}

/** Whether Cactus is light or dark. */
enum class Appearance { SYSTEM, LIGHT, DARK }
