package com.boufnar.cactus.adblock

/** The kinds of request that filter lists tell apart, as bits. */
internal object Kind {
    const val SCRIPT = 1
    const val IMAGE = 2
    const val STYLESHEET = 4
    const val SUBDOCUMENT = 8
    const val XHR = 16
    const val MEDIA = 32
    const val FONT = 64
    const val WEBSOCKET = 128
    const val PING = 256
    const val OBJECT = 512
    const val OTHER = 1024
    /** Everything a page loads. A new window is something else, so it isn't part of this. */
    const val ALL = 2047
    const val POPUP = 2048

    private val byExtension = mapOf(
        "js" to SCRIPT, "mjs" to SCRIPT, "css" to STYLESHEET, "json" to XHR,
        "woff" to FONT, "woff2" to FONT, "ttf" to FONT, "otf" to FONT,
        "mp4" to MEDIA, "webm" to MEDIA, "m4s" to MEDIA, "mp3" to MEDIA, "m4a" to MEDIA,
        "gif" to IMAGE, "png" to IMAGE, "jpg" to IMAGE, "jpeg" to IMAGE, "webp" to IMAGE, "svg" to IMAGE
    )

    /**
     * WebView doesn't say what a request is for, so this is the set of kinds it could be,
     * judged by the Accept header and the file name. Pings, plug-ins and WebSockets are
     * left out: a list rule like "all pings to third parties" would stop nearly everything.
     */
    fun guess(url: String, accept: String?): Int {
        when {
            accept == null -> Unit
            accept.startsWith("text/html") -> return SUBDOCUMENT
            accept.startsWith("image/") -> return IMAGE
            accept.startsWith("text/css") -> return STYLESHEET
            accept != "*/*" -> return XHR
        }
        val end = url.indexOfAny(charArrayOf('?', '#')).let { if (it < 0) url.length else it }
        val name = url.substring(url.lastIndexOf('/', end - 1) + 1, end)
        byExtension[name.substringAfterLast('.', "").lowercase()]?.let { return it }
        return SCRIPT or XHR or MEDIA or FONT or OTHER
    }
}

internal object Hosts {
    /** The host of a web address in lower case, or an empty text. */
    fun of(url: String): String {
        val scheme = url.indexOf("://")
        if (scheme < 0) return ""
        var start = scheme + 3
        var end = start
        while (end < url.length && url[end] != '/' && url[end] != '?' && url[end] != '#') end++
        url.lastIndexOf('@', end - 1).let { if (it >= start) start = it + 1 }
        if (start < end && url[start] == '[') return url.substring(start, end).substringBefore(']') + "]"
        val port = url.indexOf(':', start)
        return url.substring(start, if (port in start until end) port else end).lowercase().trimEnd('.')
    }

    /**
     * The part of a host that one owner registers, such as example.co.uk. This is a rule of thumb, because
     * the full list of public suffixes is large. A wrong guess only affects rules about third parties.
     */
    fun site(host: String): String {
        if (host.isEmpty() || host[0] == '[' || host.last().isDigit()) return host
        val top = host.lastIndexOf('.')
        if (top <= 0) return host
        val second = host.lastIndexOf('.', top - 1)
        if (second < 0) return host
        val shared = host.length - top - 1 == 2 && host.substring(second + 1, top) in COUNTRY_SECOND_LEVELS ||
            host.substring(second + 1) in SHARED_HOSTS
        return host.substring(if (shared) host.lastIndexOf('.', second - 1) + 1 else second + 1)
    }

    private val COUNTRY_SECOND_LEVELS =
        setOf("co", "com", "net", "org", "gov", "gob", "gouv", "edu", "ac", "or", "ne", "go", "nom", "mil", "info")
    private val SHARED_HOSTS = setOf(
        "github.io", "gitlab.io", "blogspot.com", "pages.dev", "workers.dev", "web.app", "firebaseapp.com",
        "netlify.app", "vercel.app", "herokuapp.com", "cloudfront.net", "azurewebsites.net"
    )

    /** Calls [visit] with the hash of the host and of each parent domain, longest last, until it returns true. */
    inline fun anySuffix(host: String, visit: (Long) -> Boolean): Boolean {
        var hash = HASH_START
        for (i in host.length - 1 downTo 0) {
            if (host[i] == '.' && visit(hash)) return true
            hash = (hash xor host[i].code.toLong()) * HASH_PRIME
        }
        return host.isNotEmpty() && visit(hash)
    }

    fun hash(host: String): Long {
        var hash = HASH_START
        for (i in host.length - 1 downTo 0) hash = (hash xor host[i].code.toLong()) * HASH_PRIME
        return hash
    }

    // FNV-1a. With 64 bits, two hosts sharing a hash is practically impossible.
    const val HASH_START = -3750763034362895579L
    const val HASH_PRIME = 1099511628211L
}
