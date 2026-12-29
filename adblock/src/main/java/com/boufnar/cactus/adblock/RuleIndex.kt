package com.boufnar.cactus.adblock

/**
 * Finds the few rules that could match an address, so that tens of thousands don't have to be tried.
 * Each rule is stored under one word that every matching address must contain.
 */
internal class RuleIndex {
    private val byWord = HashMap<Int, MutableList<Rule>>()
    private val byPage = HashMap<Long, MutableList<Rule>>()
    private val others = mutableListOf<Rule>()

    var size = 0
        private set
    /** Rules that have to be tried for every request. */
    val slowRules: Int get() = others.size

    fun add(rule: Rule) {
        size++
        val word = (rule.pattern as? Pattern.Text)?.let(::bestWord)
        val pages = rule.domains?.keys
        when {
            word != null -> byWord.getOrPut(word) { ArrayList(1) }.add(rule)
            pages != null -> pages.forEach { page -> byPage.getOrPut(page) { ArrayList(1) }.add(rule) }
            else -> others += rule
        }
    }

    /** A matching rule, preferring one that exceptions can't undo. */
    fun find(target: Target): Rule? {
        var found: Rule? = null
        fun search(rules: List<Rule>?): Boolean {
            if (rules == null) return false
            for (rule in rules) {
                if (found != null && !rule.important || !rule.matches(target)) continue
                found = rule
                if (rule.important) return true
            }
            return false
        }
        if (search(others)) return found
        if (Hosts.anySuffix(target.pageHost) { search(byPage[it]) }) return found
        eachWord(target.lower) { start, end -> if (search(byWord[hash(target.lower, start, end)])) return found }
        return found
    }

    private fun bestWord(pattern: Pattern.Text): Int? {
        val text = pattern.body
        var best: Int? = null
        var bestCrowd = Int.MAX_VALUE
        var bestLength = 0
        eachWord(text) { start, end ->
            // At an open edge or next to a *, the word in the address could be longer
            val whole = (if (start == 0) !pattern.openStart else text[start - 1] != '*') &&
                (if (end == text.length) !pattern.openEnd else text[end] != '*')
            if (whole) {
                val word = hash(text, start, end)
                val crowd = byWord[word]?.size ?: 0
                if (crowd < bestCrowd || crowd == bestCrowd && end - start > bestLength) {
                    best = word
                    bestCrowd = crowd
                    bestLength = end - start
                }
            }
        }
        return best
    }

    private inline fun eachWord(text: String, visit: (Int, Int) -> Unit) {
        var start = -1
        for (i in 0..text.length) {
            val inWord = i < text.length && (text[i] in 'a'..'z' || text[i] in '0'..'9')
            if (inWord && start < 0) start = i
            if (!inWord && start >= 0) {
                if (i - start >= 2) visit(start, i)
                start = -1
            }
        }
    }

    private fun hash(text: String, start: Int, end: Int): Int {
        var hash = 0
        for (i in start until end) hash = hash * 31 + text[i].code
        return hash
    }
}
