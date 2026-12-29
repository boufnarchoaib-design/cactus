package com.boufnar.cactus.update

object Versions {
    /** Compares versions such as 0.4.0 and 0.10 number by number. Anything unreadable is never newer. */
    fun isNewer(candidate: String, current: String): Boolean {
        val new = parts(candidate) ?: return false
        val old = parts(current) ?: return false
        for (i in 0 until maxOf(new.size, old.size)) {
            val difference = new.getOrElse(i) { 0 } - old.getOrElse(i) { 0 }
            if (difference != 0) return difference > 0
        }
        return false
    }

    private fun parts(version: String): List<Int>? =
        version.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: return null }
}
