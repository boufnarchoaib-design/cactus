package com.boufnar.cactus.engine

/** [pageUrl] is the page that asked for [url]. */
data class FilterRequest(
    val url: String,
    val pageUrl: String,
    val isMainFrame: Boolean
)

/** Decides which requests never leave the phone. The ad blocker plugs in here. */
fun interface RequestFilter {
    /** Called on WebView's network threads for every request, so it must be fast and thread-safe. */
    fun shouldBlock(request: FilterRequest): Boolean
}
