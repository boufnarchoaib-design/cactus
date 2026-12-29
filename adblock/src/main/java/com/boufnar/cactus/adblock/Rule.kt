package com.boufnar.cactus.adblock

/** The sites a rule applies to, from its domain= option. */
internal class Domains(text: String) {
    private val included: LongArray
    private val excluded: LongArray
    /** Entries such as "google.*", without the ending ".*". */
    private val anyEnding: List<String>

    init {
        val parts = text.split('|').filter { it.isNotEmpty() }
        val (no, yes) = parts.partition { it.startsWith('~') }
        val (open, plain) = yes.partition { it.endsWith(".*") }
        included = LongArray(plain.size) { Hosts.hash(plain[it]) }.apply { sort() }
        excluded = LongArray(no.size) { Hosts.hash(no[it].substring(1)) }.apply { sort() }
        anyEnding = open.map { it.removeSuffix(".*") }
    }

    /** Hashes to find this rule by, or null when it isn't limited to known domains. */
    val keys: LongArray? get() = included.takeIf { it.isNotEmpty() && anyEnding.isEmpty() }

    fun matches(pageHost: String): Boolean {
        var allowed = included.isEmpty() && anyEnding.isEmpty()
        if (anyEnding.isNotEmpty()) {
            val site = Hosts.site(pageHost)
            val name = pageHost.removeSuffix(site) + site.substringBefore('.')
            if (anyEnding.any { name == it || name.endsWith(".$it") }) allowed = true
        }
        // The longest matching domain decides, and it comes last
        Hosts.anySuffix(pageHost) { hash ->
            if (included.binarySearch(hash) >= 0) allowed = true
            if (excluded.binarySearch(hash) >= 0) allowed = false
            false
        }
        return allowed
    }
}

internal enum class Party { ANY, FIRST, THIRD }

/** What a rule needs to know about a request. */
internal class Target(val url: String, val pageHost: String, val kinds: Int) {
    val lower = url.lowercase()
    val host = Hosts.of(lower)
    /** Null when the page isn't known. */
    val thirdParty: Boolean? = if (pageHost.isEmpty()) null else Hosts.site(host) != Hosts.site(pageHost)
}

/** One rule with a pattern. Rules that only name a host are kept as hashes by [FilterSet]. */
internal class Rule(
    val pattern: Pattern,
    private val kinds: Int,
    private val party: Party,
    val domains: Domains?,
    val important: Boolean
) {
    fun matches(target: Target): Boolean {
        if (kinds and target.kinds == 0) return false
        if (party != Party.ANY && target.thirdParty != (party == Party.THIRD)) return false
        if (domains != null && !domains.matches(target.pageHost)) return false
        return pattern.matches(target)
    }
}

internal sealed interface Pattern {
    fun matches(target: Target): Boolean

    class Expression(private val source: String) : Pattern {
        // Most are never needed. An invalid one matches nothing.
        private val regex by lazy { runCatching { Regex(source, RegexOption.IGNORE_CASE) }.getOrNull() }
        override fun matches(target: Target) = regex?.containsMatchIn(target.url) == true
    }

    /** Text where * stands for anything and ^ for a separator or the end. */
    class Text(text: String) : Pattern {
        private enum class Start { ANYWHERE, ADDRESS, HOST }

        private val start = when {
            text.startsWith("||") -> Start.HOST
            text.startsWith("|") -> Start.ADDRESS
            else -> Start.ANYWHERE
        }
        private val toEnd = text.length > 1 && text.endsWith("|")
        /** Without the anchors, and without a * at either end, which would change nothing. */
        val body: String
        val openStart: Boolean
        val openEnd: Boolean

        init {
            val inner = text.trimStart('|').let { if (toEnd) it.dropLast(1) else it }
            body = inner.trim('*')
            openStart = start == Start.ANYWHERE || inner.startsWith('*')
            openEnd = !toEnd || inner.endsWith('*')
        }

        override fun matches(target: Target): Boolean {
            val url = target.lower
            if (body.isEmpty()) return true
            if (openStart) return (0..url.length).any { matchAt(url, it) }
            if (start == Start.ADDRESS) return matchAt(url, 0)
            val host = url.indexOf(target.host, url.indexOf("://") + 3)
            if (host < 0) return false
            if (matchAt(url, host)) return true
            for (i in host until host + target.host.length) if (url[i] == '.' && matchAt(url, i + 1)) return true
            return false
        }

        private fun matchAt(url: String, from: Int): Boolean {
            var u = from
            var p = 0
            var star = -1
            var starUrl = 0
            while (true) {
                if (p == body.length) {
                    if (openEnd || u == url.length) return true
                } else {
                    val c = body[p]
                    if (c == '*') {
                        star = ++p
                        starUrl = u
                        continue
                    }
                    if (u < url.length && (c == url[u] || c == '^' && isSeparator(url[u]))) {
                        p++
                        u++
                        continue
                    }
                    if (c == '^' && u == url.length && p == body.length - 1) return true
                }
                if (star < 0 || ++starUrl > url.length) return false
                p = star
                u = starUrl
            }
        }

        private fun isSeparator(c: Char) = !(c.isLetterOrDigit() || c == '_' || c == '-' || c == '.' || c == '%')
    }
}
