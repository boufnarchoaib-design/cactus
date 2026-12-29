package com.boufnar.cactus.adblock

import android.content.Context
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Checks requests against the filter lists and keeps the lists up to date. */
class AdBlocker(context: Context, private val scope: CoroutineScope) {
    class Settings(val enabled: Boolean, val allowedSites: Set<String>)

    private val lists = FilterLists(context)
    private val ready = CountDownLatch(1)
    private val updating = Mutex()
    private var lastTry = 0L
    @Volatile private var settings: Settings? = null
    @Volatile private var rules: FilterSet? = null

    private val _listDate = MutableStateFlow(0L)
    /** When the lists in use were made, or 0 while they load. */
    val listDate: StateFlow<Long> = _listDate.asStateFlow()

    /** Must be called at launch. Requests wait until then. */
    fun apply(new: Settings) {
        settings = new
        if (!new.enabled) ready.countDown() else if (rules == null) scope.launch { updating.withLock { if (rules == null) load() } }
    }

    private suspend fun load() = withContext(Dispatchers.Default) {
        try {
            val loaded = lists.load()
            rules = loaded.rules
            _listDate.value = loaded.date
        } finally {
            ready.countDown()
        }
    }

    /** Called on network threads. The first requests after launch wait a moment for the lists. */
    fun shouldBlock(url: String, pageUrl: String, accept: String?): Boolean {
        if (settings?.enabled != false) ready.await(MAX_WAIT_SECONDS, TimeUnit.SECONDS)
        val settings = settings ?: return false
        if (!settings.enabled || isAllowed(pageUrl, settings.allowedSites)) return false
        return rules?.blocks(url, pageUrl, accept) == true
    }

    /**
     * For a window that a tap on the page at [pageUrl] opened. [linkUrl] is the link that was tapped, if there was one.
     * A link that also opens a window of an unrelated site is a common trick of ads that no list knows yet.
     */
    fun shouldBlockPopup(url: String, pageUrl: String, linkUrl: String?): Boolean {
        val settings = settings ?: return false
        if (!settings.enabled || isAllowed(pageUrl, settings.allowedSites)) return false
        return rules?.blocksPopup(url, pageUrl) == true || isHijacked(url, pageUrl, linkUrl)
    }

    /** The style sheet that hides ad spaces on a page. Null while the lists load, empty when nothing is hidden. */
    fun hidingStyle(pageUrl: String): String? {
        val settings = settings ?: return null
        if (!settings.enabled || isAllowed(pageUrl, settings.allowedSites)) return ""
        return rules?.hidingStyle(pageUrl)
    }

    /** Downloads the lists when they are a week old. */
    fun updateIfOld() {
        scope.launch {
            val now = System.currentTimeMillis()
            if (settings?.enabled != true || now - lastTry < HOUR) return@launch
            updating.withLock { if (rules == null) load() }
            if (now - listDate.value > WEEK) update()
        }
    }

    /** False when the lists couldn't be downloaded. The old ones stay in use then. */
    suspend fun update(): Boolean = updating.withLock {
        lastTry = System.currentTimeMillis()
        try {
            withContext(Dispatchers.IO) { lists.download() }
            load()
            true
        } catch (_: IOException) {
            false
        }
    }

    companion object {
        private const val MAX_WAIT_SECONDS = 5L
        private const val HOUR = 3_600_000L
        private const val WEEK = 7 * 24 * HOUR

        internal fun isHijacked(url: String, pageUrl: String, linkUrl: String?): Boolean {
            if (linkUrl == null) return false
            // Links without a target of their own are buttons, and those may open anything
            if (linkUrl.substringBefore('#') == pageUrl.substringBefore('#')) return false
            val link = Hosts.site(Hosts.of(linkUrl))
            val opened = Hosts.site(Hosts.of(url))
            return link.isNotEmpty() && opened.isNotEmpty() && opened != link && opened != Hosts.site(Hosts.of(pageUrl))
        }

        /** The name a site is saved under when its ads are allowed. */
        fun siteOf(url: String): String = Hosts.of(url).removePrefix("www.")

        fun isAllowed(pageUrl: String, sites: Set<String>): Boolean {
            if (sites.isEmpty()) return false
            val host = siteOf(pageUrl)
            return sites.any { host == it || host.endsWith(".$it") }
        }
    }
}
