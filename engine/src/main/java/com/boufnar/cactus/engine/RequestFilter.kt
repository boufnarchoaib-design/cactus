package com.boufnar.cactus.engine

/** Something the page at [pageUrl] wants to load. [accept] is the request's Accept header. */
data class FilterRequest(
    val url: String,
    val pageUrl: String,
    val accept: String?
)

/** Decides which requests never leave the phone. The ad blocker plugs in here. */
fun interface RequestFilter {
    /** Called on WebView's network threads for everything a page loads, so it must be fast and thread-safe. */
    fun shouldBlock(request: FilterRequest): Boolean
}
