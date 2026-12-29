package com.boufnar.cactus.engine

import org.json.JSONArray
import org.json.JSONObject

/** Small scripts that Cactus runs in pages. */
internal object PageScripts {
    /** Does nothing when the page has the styles already. */
    fun addStyle(css: String): String = """
        (function (css) {
            var key = Symbol.for('style');
            if (document[key]) return;
            Object.defineProperty(document, key, { value: true });
            try {
                // Unlike a style element, this also works on pages that forbid inline styles
                var sheet = new CSSStyleSheet();
                sheet.replaceSync(css);
                document.adoptedStyleSheets = Array.prototype.concat.call([], Array.from(document.adoptedStyleSheets), sheet);
            } catch (e) {
                var style = document.createElement('style');
                style.textContent = css;
                (document.head || document.documentElement).appendChild(style);
            }
        })(${JSONObject.quote(css)})
    """

    /** Hides the frames and images whose addresses were blocked. */
    fun hideBlocked(urls: Collection<String>): String = """
        (function (urls) {
            document.querySelectorAll('iframe,img').forEach(function (e) {
                if (urls.has(e.src) || urls.has(e.currentSrc)) e.style.setProperty('display', 'none', 'important');
            });
        })(new Set(${JSONArray(urls)}))
    """
}
