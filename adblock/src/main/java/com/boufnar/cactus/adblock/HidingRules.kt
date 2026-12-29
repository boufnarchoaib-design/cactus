package com.boufnar.cactus.adblock

/**
 * Rules that hide what blocked ads leave behind, such as empty boxes. Reading it is safe from any thread.
 * Selectors with extensions that only other blockers know are left out.
 */
internal class HidingRules private constructor(
    private val generic: Set<String>,
    /** For all sites except some. */
    private val genericExcept: List<Pair<String, Domains>>,
    private val bySite: Map<Long, List<String>>,
    private val exceptions: Map<Long, Set<String>>
) {
    val size: Int get() = generic.size + genericExcept.size + bySite.values.sumOf { it.size }

    /** Nearly all pages need the same one, so it is made once. */
    private val genericStyle = style(generic)

    /** A style sheet for a page on [host]. */
    fun styleFor(host: String, withGeneric: Boolean, withSpecific: Boolean): String {
        val allowed = HashSet<String>()
        val selectors = LinkedHashSet<String>()
        Hosts.anySuffix(host) { hash ->
            exceptions[hash]?.let(allowed::addAll)
            if (withSpecific) bySite[hash]?.let(selectors::addAll)
            false
        }
        if (withGeneric) genericExcept.forEach { (selector, domains) -> if (domains.matches(host)) selectors += selector }
        selectors -= allowed
        val common = when {
            !withGeneric -> ""
            allowed.none { it in generic } -> genericStyle
            else -> style(generic - allowed)
        }
        return common + style(selectors)
    }

    class Builder {
        private val generic = LinkedHashSet<String>()
        private val genericExcept = mutableListOf<Pair<String, Domains>>()
        private val bySite = HashMap<Long, MutableList<String>>()
        private val exceptions = HashMap<Long, MutableSet<String>>()
        private val allowedEverywhere = HashSet<String>()

        fun add(line: String) {
            val exception = "#@#" in line
            val mark = if (exception) "#@#" else "##"
            val at = line.indexOf(mark)
            val selector = line.substring(at + mark.length).trim()
            if (!isUsable(selector)) return
            val sites = line.substring(0, at).lowercase().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (sites.any { '*' in it || '/' in it }) return
            val (no, yes) = sites.partition { it.startsWith('~') }
            when {
                exception && yes.isEmpty() -> allowedEverywhere += selector
                exception -> yes.forEach { exceptions.getOrPut(Hosts.hash(it)) { HashSet() }.add(selector) }
                yes.isEmpty() && no.isEmpty() -> generic += selector
                yes.isEmpty() -> genericExcept += selector to Domains(no.joinToString("|"))
                else -> {
                    yes.forEach { bySite.getOrPut(Hosts.hash(it)) { ArrayList(1) }.add(selector) }
                    no.forEach { exceptions.getOrPut(Hosts.hash(it.substring(1))) { HashSet() }.add(selector) }
                }
            }
        }

        fun build() = HidingRules(generic - allowedEverywhere, genericExcept, bySite, exceptions)
    }

    companion object {
        private val OTHER_KINDS = listOf("#?#", "#$#", "#%#", "#@?#", "#@$#", "##+js", "##^")

        fun isHidingRule(line: String): Boolean =
            line.length > 3 && line[0] != '!' && ("##" in line || "#@#" in line) && OTHER_KINDS.none { it in line }

        // Braces or comments could turn a selector into other styles
        private fun isUsable(selector: String) =
            selector.isNotEmpty() && ":-abp-" !in selector && ":style(" !in selector &&
                selector.none { it == '{' || it == '}' } && "/*" !in selector

        private val SIMPLE = Regex("[.#][A-Za-z_][A-Za-z0-9_-]*")
        private const val HIDE = "{display:none!important}\n"

        /** One selector that WebView doesn't understand spoils its whole rule, so only simple ones share a rule. */
        private fun style(selectors: Collection<String>): String {
            val (simple, others) = selectors.partition(SIMPLE::matches)
            return buildString {
                simple.chunked(500).forEach { it.joinTo(this, ",").append(HIDE) }
                others.forEach { append(it).append(HIDE) }
            }
        }
    }
}
