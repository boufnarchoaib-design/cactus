package com.boufnar.cactus.engine

import android.app.DownloadManager
import android.content.Context
import androidx.core.content.edit
import org.json.JSONException
import org.json.JSONObject

/** A download that can start again. [restarts] counts how often Cactus did that by itself. */
internal class Retry(val request: DownloadRequest, val restarts: Int)

/**
 * Android only continues a broken download when the server helps with that, and otherwise gives up. It also doesn't
 * tell which cookies a download used. So this keeps what is needed to start again until the file has arrived.
 */
internal class DownloadRetries(context: Context) {
    private val saved = context.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    /** Private tabs must not leave anything on the phone. */
    private val hidden = mutableMapOf<Long, Retry>()

    operator fun get(id: Long): Retry? = hidden[id] ?: saved.getString(id.toString(), null)?.let(::read)

    operator fun set(id: Long, retry: Retry) {
        if (retry.request.isPrivate) hidden[id] = retry else saved.edit { putString(id.toString(), write(retry)) }
    }

    fun remove(id: Long) {
        hidden -= id
        if (saved.contains(id.toString())) saved.edit { remove(id.toString()) }
    }

    /** Forgets all downloads except [ids]. */
    fun keepOnly(ids: Set<Long>) {
        hidden.keys.retainAll(ids)
        val old = saved.all.keys.filter { it.toLongOrNull() !in ids }
        if (old.isNotEmpty()) saved.edit { old.forEach(::remove) }
    }

    private fun write(retry: Retry): String = with(retry.request) {
        // Leaves out what is null
        JSONObject().put("url", url).put("name", fileName).put("type", mimeType).put("size", size)
            .put("agent", userAgent).put("page", pageUrl).put("cookies", cookies).put("restarts", retry.restarts)
            .toString()
    }

    private fun read(text: String): Retry? = try {
        val json = JSONObject(text)
        fun value(key: String) = if (json.has(key)) json.getString(key) else null
        val request = DownloadRequest(
            json.getString("url"), json.getString("name"), value("type"), json.optLong("size", -1),
            value("agent"), value("page"), value("cookies")
        )
        Retry(request, json.optInt("restarts"))
    } catch (_: JSONException) {
        null
    }

    companion object {
        private const val MAX_RESTARTS = 3

        /** True when the connection broke. Starting again doesn't help when the site refuses or the phone is full. */
        fun shouldRestart(reason: Int, restarts: Int): Boolean =
            restarts < MAX_RESTARTS &&
                (reason == DownloadManager.ERROR_CANNOT_RESUME || reason == DownloadManager.ERROR_HTTP_DATA_ERROR)
    }
}
