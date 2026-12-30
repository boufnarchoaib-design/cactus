package com.boufnar.cactus.engine

import android.annotation.SuppressLint
import android.webkit.MimeTypeMap
import android.webkit.WebView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.IOException
import java.io.OutputStream
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException
import org.json.JSONObject

/** The bytes of a file that didn't come from a server. */
fun interface PageContent {
    /** Tells how many bytes were written so far. Throws an [IOException] when the page stops answering. */
    suspend fun writeTo(out: OutputStream, onProgress: (Long) -> Unit)
}

/** A file made by a page. [name] is what the page calls it, and can be empty. */
internal class PageFile(val name: String, val type: String, val size: Long, val content: PageContent)

/**
 * Gets files that a page made itself (blob: addresses). They exist only inside the page, so a script there
 * keeps track of them and hands them over in pieces. It answers questions, but can't start a download.
 */
internal class PageFiles(view: WebView) {
    private class Frame(val origin: String, val proxy: JavaScriptReplyProxy)

    /** The frames that made files, newest last. */
    private val frames = ArrayDeque<Frame>()
    private val waiting = mutableMapOf<String, CompletableDeferred<String>>()

    init {
        @SuppressLint("RequiresFeature")
        if (supported) {
            WebViewCompat.addWebMessageListener(view, PORT, setOf("*")) { _, message, origin, _, proxy ->
                onMessage(message.data.orEmpty(), origin.toString(), proxy)
            }
            WebViewCompat.addDocumentStartJavaScript(view, SCRIPT, setOf("*"))
        }
    }

    private fun onMessage(text: String, origin: String, proxy: JavaScriptReplyProxy) {
        if (text.isEmpty()) {
            frames.addLast(Frame(origin, proxy))
            if (frames.size > MAX_FRAMES) frames.removeFirst()
        } else {
            waiting.remove(text.substringBefore('\n'))?.complete(text.substringAfter('\n', ""))
        }
    }

    /** Sends [question] to [to], and waits for the first answer. */
    @SuppressLint("RequiresFeature")
    private suspend fun ask(to: List<Frame>, question: JSONObject, time: Long): String? {
        if (to.isEmpty()) return null
        // Nobody else can know this number, so nobody else can answer
        val id = UUID.randomUUID().toString()
        val answer = CompletableDeferred<String>()
        waiting[id] = answer
        try {
            to.forEach { it.proxy.postMessage(question.put("id", id).toString()) }
            return withTimeoutOrNull(time) { answer.await() }
        } finally {
            waiting.remove(id)
        }
    }

    /** What the page wanted to call the data: address that was just tapped. */
    suspend fun nameOfData(): String {
        delay(MESSAGE_DELAY)
        return ask(frames.toList(), JSONObject().put("ask", "name"), NAME_TIME).orEmpty()
    }

    /** Null when no frame of this page has a file at [url]. */
    suspend fun find(url: String): PageFile? {
        delay(MESSAGE_DELAY)
        // Other sites inside the page must not answer for this one
        val owners = frames.filter { it.origin == blobOrigin(url) }
        val answer = ask(owners, JSONObject().put("ask", "file").put("url", url), FIND_TIME) ?: return null
        val file = try {
            JSONObject(answer)
        } catch (_: JSONException) {
            return null
        }
        val size = file.optLong("size", -1)
        if (size < 0) return null
        return PageFile(file.optString("name"), file.optString("type"), size) { out, onProgress ->
            copy(owners, url, size, out, onProgress)
        }
    }

    private suspend fun copy(owners: List<Frame>, url: String, size: Long, out: OutputStream, onProgress: (Long) -> Unit) {
        var done = 0L
        while (done < size) {
            val end = minOf(size, done + PIECE)
            val question = JSONObject().put("ask", "piece").put("url", url).put("from", done).put("to", end)
            val piece = withContext(Dispatchers.Main) { ask(owners, question, PIECE_TIME) }
                ?: throw IOException("The page stopped answering")
            val bytes = try {
                Base64.getDecoder().decode(piece)
            } catch (e: IllegalArgumentException) {
                throw IOException(e)
            }
            if (bytes.size.toLong() != end - done) throw IOException("The page sent something else")
            withContext(Dispatchers.IO) { out.write(bytes) }
            done = end
            onProgress(done)
        }
    }

    companion object {
        /** Older versions of WebView can't talk to pages safely. */
        val supported: Boolean by lazy {
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) &&
                WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        }

        private const val PORT = "cactusFiles"
        private const val MAX_FRAMES = 50
        private const val PIECE = 512 * 1024L
        /** WebView announces a download before the messages of the page arrive. */
        private const val MESSAGE_DELAY = 200L
        private const val NAME_TIME = 500L
        private const val FIND_TIME = 3_000L
        private const val PIECE_TIME = 30_000L

        /**
         * Remembers files by address, also for a while after the page gave the address up, which many do right
         * after the tap. The page itself doesn't get to see the port.
         */
        private val SCRIPT = """
            (function () {
                var port = window.$PORT;
                if (!port) return;
                try { delete window.$PORT; } catch (e) { }
                var files = new Map(), known = false, last = { url: '', name: '' };
                var make = URL.createObjectURL, drop = URL.revokeObjectURL;
                function hello() {
                    if (!known) { known = true; port.postMessage(''); }
                }
                function note(link) {
                    if (!link.hasAttribute('download') || !/^(blob|data):/i.test(link.href)) return;
                    last = { url: link.href, name: link.download };
                    hello();
                }
                URL.createObjectURL = function (object) {
                    var url = make.apply(URL, arguments);
                    if (object instanceof Blob) { files.set(url, object); hello(); }
                    return url;
                };
                URL.revokeObjectURL = function (url) {
                    drop.apply(URL, arguments);
                    if (files.has(url)) setTimeout(function () { files.delete(url); }, 60000);
                };
                window.addEventListener('click', function (event) {
                    var link = event.composedPath().find(function (e) { return e instanceof HTMLAnchorElement; });
                    if (link) note(link);
                }, true);
                // Links that aren't part of the page don't send their clicks to the window
                var click = HTMLElement.prototype.click, dispatch = EventTarget.prototype.dispatchEvent;
                HTMLAnchorElement.prototype.click = function () { note(this); return click.apply(this, arguments); };
                HTMLAnchorElement.prototype.dispatchEvent = function (event) {
                    if (event && event.type === 'click') note(this);
                    return dispatch.apply(this, arguments);
                };
                port.onmessage = function (event) {
                    var q = JSON.parse(event.data);
                    function answer(text) { port.postMessage(q.id + '\n' + text); }
                    if (q.ask === 'name') {
                        if (/^data:/i.test(last.url)) answer(last.name);
                    } else if (q.ask === 'file') {
                        var file = files.get(q.url);
                        // Files made by a worker aren't in the list
                        (file ? Promise.resolve(file) : fetch(q.url).then(function (r) { return r.blob(); })).then(function (blob) {
                            files.set(q.url, blob);
                            var name = last.url === q.url && last.name || blob.name || '';
                            answer(JSON.stringify({ name: name, type: blob.type, size: blob.size }));
                        }, function () { });
                    } else if (q.ask === 'piece' && files.has(q.url)) {
                        var reader = new FileReader();
                        reader.onload = function () { answer(reader.result.slice(reader.result.indexOf(',') + 1)); };
                        reader.readAsDataURL(files.get(q.url).slice(q.from, q.to));
                    }
                };
            })()
        """
    }
}

/** The site that made a blob: address, as in "blob:https://example.com/1234". */
internal fun blobOrigin(url: String): String = url.substringAfter(':').substringBeforeLast('/')

/** The type and content of a data: address, or null when it is broken. */
internal fun readDataUrl(url: String): Pair<String, ByteArray>? {
    val comma = url.indexOf(',')
    if (!url.startsWith("data:", ignoreCase = true) || comma < 0) return null
    val header = url.substring(5, comma).trim()
    val body = percentDecode(url.substring(comma + 1).substringBefore('#'))
    val type = header.substringBefore(';').trim().lowercase().ifEmpty { "text/plain" }
    if (!header.endsWith(";base64", ignoreCase = true)) return type to body
    return try {
        type to Base64.getDecoder().decode(String(body, Charsets.ISO_8859_1).filterNot { it.isWhitespace() })
    } catch (_: IllegalArgumentException) {
        null
    }
}

private fun percentDecode(text: String): ByteArray {
    val bytes = text.toByteArray()
    val out = java.io.ByteArrayOutputStream(bytes.size)
    var i = 0
    while (i < bytes.size) {
        val high = if (bytes[i] == '%'.code.toByte() && i + 2 < bytes.size) Character.digit(bytes[i + 1].toInt(), 16) else -1
        val low = if (high >= 0) Character.digit(bytes[i + 2].toInt(), 16) else -1
        if (low >= 0) {
            out.write(high * 16 + low)
            i += 3
        } else {
            out.write(bytes[i].toInt())
            i++
        }
    }
    return out.toByteArray()
}

/** Makes a name that came from a page safe to use for a file. [extension] is added when it has none. */
internal fun safeFileName(name: String, extension: String?): String {
    // Invisible characters could make a program look like a picture
    val clean = name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}\p{Cf}]"""), "_").trim(' ', '.').ifEmpty { "download" }
    val ending = clean.substringAfterLast('.', "").takeIf { it.length in 1..10 }
    val base = if (ending == null) clean else clean.dropLast(ending.length + 1)
    val shown = ending ?: extension?.ifEmpty { null }
    return base.take(100).ifEmpty { "download" } + if (shown == null) "" else ".$shown"
}

internal fun extensionOf(type: String): String? =
    MimeTypeMap.getSingleton().getExtensionFromMimeType(type.substringBefore(';').trim().lowercase())
