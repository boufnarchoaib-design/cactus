package com.boufnar.cactus.engine

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.webkit.WebChromeClient

data class BrowserState(
    val tabs: List<TabInfo> = emptyList(),
    val currentId: Long = 0,
    /** Every group has at least one tab. */
    val groups: List<TabGroup> = emptyList()
) {
    val current: TabInfo? get() = tabs.find { it.id == currentId }
}

/** Tabs that belong together. [color] is a number that the screen turns into a color. */
data class TabGroup(val id: Long, val name: String, val color: Int)

data class TabInfo(
    val id: Long,
    val url: String = "",
    val title: String = "",
    /** The tab whose link opened this one. Going back from the first page returns there. */
    val parentId: Long? = null,
    /** True until the tab opens its first page. Such a tab has no WebView. */
    val isStartPage: Boolean = true,
    val progress: Int = 0,
    val loading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val error: PageError? = null,
    /** False until the site answered. Before that, nothing is known about its connection. */
    val committed: Boolean = false,
    /** How many requests of this page the filter stopped. */
    val blocked: Int = 0,
    /** Goes up when the tab gets a new WebView, so the screen knows to show that one. */
    val generation: Int = 0,
    /** Has its own cookies, and is never written to the history or the saved tabs. */
    val isPrivate: Boolean = false,
    val groupId: Long? = null,
    /** Asks sites for the version they show on computers. */
    val desktop: Boolean = false
) {
    val isSecure: Boolean get() = committed && error == null && url.startsWith("https://", ignoreCase = true)
}

data class PageError(val kind: Kind, val url: String, val detail: String = "") {
    enum class Kind { CONNECTION, CERTIFICATE, CRASHED }
}

/** What has to be remembered to bring a tab back. */
data class SavedTab(val id: Long, val url: String, val title: String, val parentId: Long?, val groupId: Long? = null)

/** What a site can only use after the user allowed it. */
enum class SitePermission { CAMERA, MICROPHONE, LOCATION }

/** Something a page wants that the user has to answer. Only one is open at a time. */
sealed interface Prompt {
    data class Download(val request: DownloadRequest) : Prompt

    data class OpenApp(val intent: Intent, val fallbackUrl: String?, val tabId: Long) : Prompt

    /** Long press on a link or image. */
    data class LinkMenu(val linkUrl: String?, val imageUrl: String?, val tabId: Long) : Prompt

    class ChooseFiles(
        val params: WebChromeClient.FileChooserParams,
        internal val answer: (Array<Uri>?) -> Unit
    ) : Prompt

    /** [site] is the one that asks, which can be a frame inside the page of the tab. */
    class UsePermission(
        val site: String,
        val wants: Set<SitePermission>,
        val tabId: Long,
        val isPrivate: Boolean,
        /** WebView's own request, to know which one it takes back. Null for the location. */
        internal val source: Any?,
        internal val answer: (Boolean) -> Unit
    ) : Prompt
}

/** Where the search in a page is: match number [current] of [count], or zeros. */
data class FindResult(val current: Int = 0, val count: Int = 0)

/** How pages are shown. [textSize] is in percent. */
data class PageLook(val textSize: Int = 100, val dark: Boolean = false)

/** A video that fills the screen. */
class FullscreenView(val view: View, internal val callback: WebChromeClient.CustomViewCallback)

interface EngineListener {
    /** [title] is empty until the page has sent it. */
    fun onVisited(url: String, title: String)
    fun onTitle(url: String, title: String)
    /** Called for each size of the site's logo that WebView finds. */
    fun onIcon(url: String, icon: Bitmap)
    /** The page offered a file that Cactus can't get. */
    fun onDownloadUnsupported()
    /** A tap in [opener] tried to open [url] in a new tab, and the filter stopped it. */
    fun onPopupBlocked(url: String, opener: TabInfo)
}
