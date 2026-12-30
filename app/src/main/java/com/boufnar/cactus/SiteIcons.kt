package com.boufnar.cactus

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import androidx.core.net.toUri
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The logos of visited sites and of shortcuts. They come from the sites themselves, so no other
 * service learns which sites are visited. Use it on the main thread.
 */
class SiteIcons(context: Context, private val scope: CoroutineScope) {
    private val folder = File(context.filesDir, "icons")
    // One at a time, so files are written and deleted in the order it was asked for
    private val disk = Dispatchers.IO.limitedParallelism(1)
    private val icons = mutableStateMapOf<String, ImageBitmap>()
    /** Sites whose logo arrived since the app started. */
    private val fresh = mutableSetOf<String>()
    /** Sites that were asked for their logo since the app started. */
    private val asked = mutableSetOf<String>()
    private val loading = scope.launch {
        val saved = withContext(disk) {
            val files = folder.listFiles().orEmpty().sortedByDescending { it.lastModified() }
            files.drop(MAX_ICONS).forEach { it.delete() }
            files.take(MAX_ICONS).mapNotNull { file ->
                BitmapFactory.decodeFile(file.path)?.let { file.name to it.asImageBitmap() }
            }
        }
        for ((site, icon) in saved) if (site !in icons) icons[site] = icon
    }

    /** Asks the sites of [urls] for their logo, if it isn't known yet. */
    fun findMissing(urls: List<String>, userAgent: String) {
        scope.launch {
            loading.join()
            for (url in urls) {
                val site = siteKey(url.toUri().host) ?: continue
                if (site in icons || !asked.add(site)) continue
                launch {
                    try {
                        withContext(Dispatchers.IO) { IconFinder.find(url, userAgent) }?.let { add(url, it) }
                    } catch (_: IOException) {
                        // Probably offline, so the next call may try again
                        asked -= site
                    }
                }
            }
        }
    }

    operator fun get(url: String): ImageBitmap? = siteKey(url.toUri().host)?.let(icons::get)

    /** Pages offer their logo in several sizes, one after the other. The largest one stays. */
    fun add(url: String, icon: Bitmap) {
        val site = siteKey(url.toUri().host) ?: return
        if (icon.width < 8 || icon.height < 8) return
        val old = icons[site]
        val width = minOf(icon.width, MAX_SIZE)
        val isFirst = fresh.add(site)
        // One of the same size may be newer than the saved one
        if (old != null && (old.width > width || !isFirst && old.width == width)) return
        val largest = maxOf(icon.width, icon.height)
        val small = if (largest <= MAX_SIZE) icon
        else icon.scale((icon.width * MAX_SIZE / largest).coerceAtLeast(1), (icon.height * MAX_SIZE / largest).coerceAtLeast(1))
        icons[site] = small.asImageBitmap()
        scope.launch(disk) {
            try {
                folder.mkdirs()
                File(folder, site).outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } catch (_: IOException) {
                // Without space on the phone, the logo is only missing after a restart
                File(folder, site).delete()
            }
        }
    }

    /** The logos tell which sites were visited, so they go together with the history. */
    fun clear() {
        icons.clear()
        fresh.clear()
        asked.clear()
        scope.launch(disk) { folder.deleteRecursively() }
    }

    companion object {
        private const val MAX_ICONS = 400
        private const val MAX_SIZE = 128
        private val prefix = Regex("^(www|m|mobile)\\.(?=.+\\..+)")
        private val fileName = Regex("[a-z0-9._-]{1,120}")

        /** The mobile and the normal version of a site share a logo. Null when [host] can't be a file name. */
        fun siteKey(host: String?): String? =
            host?.lowercase()?.replace(prefix, "")?.takeIf { fileName.matches(it) && !it.startsWith('.') }
    }
}
