package com.boufnar.cactus.engine

import java.net.URLEncoder

object AddressInput {
    private val webUrl = Regex("^https?://[^\\s/?#]\\S*$", RegexOption.IGNORE_CASE)
    private val end = "(:\\d{1,5})?([/?#]\\S*)?$"
    private val label = "[\\p{L}\\p{N}]([\\p{L}\\p{N}_-]*[\\p{L}\\p{N}])?"
    private val domain = Regex("^($label\\.)+(\\p{L}{2,}|xn--[a-z0-9-]+)\\.?$end", RegexOption.IGNORE_CASE)
    private val octet = "(25[0-5]|2[0-4]\\d|1?\\d?\\d)"
    private val local = Regex("^(localhost|$octet(\\.$octet){3}|\\[[0-9a-f:.]+])$end", RegexOption.IGNORE_CASE)

    /** The page for what was typed: an address, or a search with [searchPrefix]. Null when empty. */
    fun toUrl(typed: String, searchPrefix: String): String? {
        val text = typed.trim()
        return when {
            text.isEmpty() -> null
            webUrl.matches(text) -> text
            domain.matches(text) -> "https://$text"
            // Devices on the local network rarely have a certificate
            local.matches(text) -> "http://$text"
            else -> searchPrefix + URLEncoder.encode(text, "UTF-8")
        }
    }

    fun isWebUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
}
