package com.boufnar.cactus.adblock

/** The rules of all lists, ready to check requests against. Reading it is safe from any thread. */
class FilterSet private constructor(
    private val hosts: LongArray,
    private val thirdPartyHosts: LongArray,
    private val blocking: RuleIndex,
    private val exceptions: RuleIndex,
    private val pageExceptions: List<Rule>,
    private val hiding: HidingRules,
    private val hidingExceptions: List<Pair<Rule, Int>>
) {
    val size: Int get() = hosts.size + thirdPartyHosts.size + blocking.size + exceptions.size + pageExceptions.size + hiding.size

    /**
     * [pageUrl] is the page that asks, or empty when unknown. [accept] is the request's Accept header.
     * Only for things a page loads, not for the page itself.
     */
    fun blocks(url: String, pageUrl: String, accept: String?): Boolean {
        if (!url.startsWith("http", ignoreCase = true)) return false
        val target = Target(url, Hosts.of(pageUrl), Kind.guess(url, accept))
        val rule = blocking.find(target)
        if (rule == null && !blocksHost(target)) return false
        if (rule?.important == true) return true
        return exceptions.find(target) == null && !isExcepted(pageUrl, target.pageHost)
    }

    /** For a window that the page at [pageUrl] opens with the address [url]. */
    fun blocksPopup(url: String, pageUrl: String): Boolean {
        if (!url.startsWith("http", ignoreCase = true)) return false
        val target = Target(url, Hosts.of(pageUrl), Kind.POPUP)
        val rule = blocking.find(target) ?: return false
        return rule.important || exceptions.find(target) == null && !isExcepted(pageUrl, target.pageHost)
    }

    /** A style sheet that hides the ads and empty ad spaces of a page. */
    fun hidingStyle(pageUrl: String): String {
        val host = Hosts.of(pageUrl)
        if (host.isEmpty()) return ""
        val page = Target(pageUrl, host, Kind.ALL)
        val off = hidingExceptions.fold(0) { off, (rule, parts) -> if (rule.matches(page)) off or parts else off }
        return hiding.styleFor(host, off and Options.HIDE_GENERIC == 0, off and Options.HIDE_SPECIFIC == 0)
    }

    private fun blocksHost(target: Target) = Hosts.anySuffix(target.host) { hash ->
        hosts.binarySearch(hash) >= 0 || target.thirdParty == true && thirdPartyHosts.binarySearch(hash) >= 0
    }

    /** Some rules switch blocking off for a whole page. */
    private fun isExcepted(pageUrl: String, pageHost: String): Boolean {
        val page = Target(pageUrl, pageHost, Kind.ALL)
        return pageExceptions.any { it.matches(page) }
    }

    class Builder {
        private val hosts = HashSet<Long>()
        private val thirdPartyHosts = HashSet<Long>()
        private val blocking = RuleIndex()
        private val exceptions = RuleIndex()
        private val pageExceptions = mutableListOf<Rule>()
        private val hiding = HidingRules.Builder()
        private val hidingExceptions = mutableListOf<Pair<Rule, Int>>()
        // Many rules share the same long list of sites
        private val domains = HashMap<String, Domains>()

        /** Adds one line of a list. Comments and rules that WebView can't apply are skipped. */
        fun add(line: String) {
            if (HidingRules.isHidingRule(line)) return hiding.add(line)
            if (!isNetworkRule(line)) return
            val exception = line.startsWith("@@")
            val text = if (exception) line.substring(2) else line
            val optionsAt = optionsStart(text)
            val pattern = (if (optionsAt < 0) text else text.substring(0, optionsAt)).trim()
            val options = if (optionsAt < 0) null else Options.parse(text.substring(optionsAt + 1), domains) ?: return

            val plain = options == null ||
                options.kinds == Kind.ALL && options.domains == null && !options.important && options.party != Party.FIRST
            if (!exception && plain && isHostOnly(pattern)) {
                val hash = Hosts.hash(pattern.substring(2, pattern.length - 1).lowercase())
                (if (options?.party == Party.THIRD) thirdPartyHosts else hosts).add(hash)
                return
            }
            val matcher = when {
                isExpression(pattern) -> Pattern.Expression(pattern.substring(1, pattern.length - 1))
                else -> Pattern.Text(pattern.lowercase())
            }
            val rule = Rule(
                matcher, options?.kinds ?: Kind.ALL, options?.party ?: Party.ANY, options?.domains,
                options?.important == true
            )
            if (exception && options?.wholePage == true) {
                pageExceptions += Rule(matcher, Kind.ALL, Party.ANY, options.domains, false)
            }
            if (exception && options != null && options.hidingOff != 0) {
                hidingExceptions += Rule(matcher, Kind.ALL, Party.ANY, options.domains, false) to options.hidingOff
            }
            if (options?.kinds != 0) (if (exception) exceptions else blocking).add(rule)
        }

        fun build() = FilterSet(
            sorted(hosts), sorted(thirdPartyHosts), blocking, exceptions, pageExceptions, hiding.build(), hidingExceptions
        )

        private fun sorted(hashes: Set<Long>) = hashes.toLongArray().apply { sort() }
    }

    companion object {
        /** False for comments and for rules that this blocker can't use. */
        fun isUsed(line: String): Boolean = isNetworkRule(line) || HidingRules.isHidingRule(line)

        /** False for comments and for rules about the elements of a page. */
        private fun isNetworkRule(line: String): Boolean =
            line.length > 2 && line[0] != '!' && line[0] != '[' && !COSMETIC.any { it in line }

        private val COSMETIC = listOf("##", "#@#", "#?#", "#$#", "#%#")

        private fun isExpression(pattern: String) =
            pattern.length > 2 && pattern.startsWith('/') && pattern.endsWith('/')

        private fun optionsStart(text: String): Int {
            if (isExpression(text)) return -1
            val at = text.lastIndexOf('$')
            if (at < 0 || at == text.length - 1) return -1
            val next = text[at + 1]
            return if (next.isLetterOrDigit() || next == '~') at else -1
        }

        private fun isHostOnly(pattern: String): Boolean {
            if (pattern.length < 4 || !pattern.startsWith("||") || !pattern.endsWith('^')) return false
            for (i in 2 until pattern.length - 1) {
                val c = pattern[i]
                if (!c.isLetterOrDigit() && c != '.' && c != '-') return false
            }
            return pattern[2] != '.' && pattern[2] != '-'
        }
    }
}

/** The part of a rule after the $ sign. */
internal class Options(
    val kinds: Int, val party: Party, val domains: Domains?, val important: Boolean, val wholePage: Boolean,
    /** Which hiding rules an exception switches off, as bits. */
    val hidingOff: Int
) {
    companion object {
        const val HIDE_GENERIC = 1
        const val HIDE_SPECIFIC = 2
        private val HIDING = mapOf(
            "generichide" to HIDE_GENERIC, "ghide" to HIDE_GENERIC, "specifichide" to HIDE_SPECIFIC,
            "elemhide" to (HIDE_GENERIC or HIDE_SPECIFIC), "document" to (HIDE_GENERIC or HIDE_SPECIFIC),
            "doc" to (HIDE_GENERIC or HIDE_SPECIFIC)
        )
        private val KINDS = mapOf(
            "script" to Kind.SCRIPT, "image" to Kind.IMAGE, "stylesheet" to Kind.STYLESHEET, "css" to Kind.STYLESHEET,
            "subdocument" to Kind.SUBDOCUMENT, "frame" to Kind.SUBDOCUMENT, "xmlhttprequest" to Kind.XHR,
            "xhr" to Kind.XHR, "media" to Kind.MEDIA, "font" to Kind.FONT, "websocket" to Kind.WEBSOCKET,
            "ping" to Kind.PING, "object" to Kind.OBJECT, "other" to Kind.OTHER, "all" to Kind.ALL,
            "popup" to Kind.POPUP,
            // About whole pages or hidden elements, not about what a page loads
            "document" to 0, "doc" to 0, "elemhide" to 0, "generichide" to 0, "ghide" to 0, "specifichide" to 0,
            "genericblock" to 0
        )

        /** Null when the rule needs something that can't be done here, such as changing headers. */
        fun parse(text: String, cache: MutableMap<String, Domains>): Options? {
            var included = 0
            var excluded = 0
            var anyIncluded = false
            var party = Party.ANY
            var domains: Domains? = null
            var important = false
            var wholePage = false
            var hidingOff = 0
            for (raw in text.split(',')) {
                val option = raw.trim().lowercase()
                val no = option.startsWith('~')
                val name = option.removePrefix("~").substringBefore('=')
                val kind = KINDS[name]
                when {
                    kind != null && no -> excluded = excluded or kind
                    kind != null -> {
                        included = included or kind
                        anyIncluded = true
                        hidingOff = hidingOff or (HIDING[name] ?: 0)
                        if (name == "document" || name == "doc") wholePage = true
                    }
                    name == "third-party" || name == "3p" -> party = if (no) Party.FIRST else Party.THIRD
                    name == "first-party" || name == "1p" -> party = if (no) Party.THIRD else Party.FIRST
                    name == "domain" || name == "from" ->
                        domains = option.substringAfter('=').let { cache.getOrPut(it) { Domains(it) } }
                    name == "important" -> important = true
                    // The replacement file isn't available, so the request is only blocked
                    name == "redirect" || name == "match-case" -> Unit
                    else -> return null
                }
            }
            val kinds = (if (anyIncluded) included else Kind.ALL) and excluded.inv()
            if (kinds == 0 && !wholePage && hidingOff == 0) return null
            return Options(kinds, party, domains, important, wholePage, hidingOff)
        }
    }
}
