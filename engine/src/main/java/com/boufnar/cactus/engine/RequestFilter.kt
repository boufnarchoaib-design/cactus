package com.boufnar.cactus.engine

/** Something the page at [pageUrl] wants to load. [accept] is the request's Accept header. */
data class FilterRequest(
    val url: String,
    val pageUrl: String,
    val accept: String?
)

/** A window that a tap on the page at [pageUrl] opened. [linkUrl] is the link under the finger, if there was one. */
data class PopupRequest(
    val url: String,
    val pageUrl: String,
    val linkUrl: String?
)

/** Decides which requests never leave the phone. The ad blocker plugs in here. */
interface RequestFilter {
    /** Called on WebView's network threads for everything a page loads, so it must be fast and thread-safe. */
    fun shouldBlock(request: FilterRequest): Boolean

    /** Called on any thread. */
    fun shouldBlockPopup(request: PopupRequest): Boolean

    /** Styles that hide the ad spaces of a page. Null when that isn't known yet. */
    fun hidingStyle(pageUrl: String): String?
}
