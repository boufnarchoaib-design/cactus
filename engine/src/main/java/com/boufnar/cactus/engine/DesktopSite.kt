package com.boufnar.cactus.engine

private val system = Regex("\\(Linux; Android[^)]*\\)")

/** What a WebView on a computer would send. The version stays, so sites still get what they can use. */
internal fun desktopUserAgent(normal: String): String =
    normal.replaceFirst(system, "(X11; Linux x86_64)").replace(" Mobile ", " ")

/** Pages made for phones ask for the width of the phone. This gives them the width of a computer instead. */
internal const val DESKTOP_WIDTH = """
(function () {
    if (window !== window.top) return;
    var width = 'width=1100';
    function fix() {
        document.querySelectorAll('meta[name="viewport" i]').forEach(function (tag) {
            if (tag.content !== width) tag.content = width;
        });
    }
    var observer = new MutationObserver(fix);
    observer.observe(document, { childList: true, subtree: true });
    window.addEventListener('load', function () { fix(); observer.disconnect(); });
})();
"""
