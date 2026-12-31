package com.boufnar.cactus.engine

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import androidx.core.net.toUri
import android.os.Environment
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class DownloadRequest(
    val url: String,
    val fileName: String,
    val mimeType: String?,
    /** In bytes, or -1 when the server didn't say. */
    val size: Long,
    val userAgent: String?,
    val pageUrl: String?,
    /** The cookies of the tab. Private tabs have their own. */
    val cookies: String?,
    /** Set when the page made the file itself, so there is nothing to fetch. */
    val content: PageContent? = null,
    val isPrivate: Boolean = false
)

data class DownloadItem(
    val id: Long,
    val name: String,
    val status: Status,
    val received: Long,
    /** -1 when unknown. */
    val total: Long,
    val mimeType: String?,
    /** What a waiting download waits for, when that is known. */
    val pause: Pause? = null,
    /** Whether a failed download can start again. */
    val canRetry: Boolean = false
) {
    enum class Status { WAITING, RUNNING, DONE, FAILED }
    enum class Pause { INTERNET, RETRY }
}

/** Downloads run in Android's own download manager, so they continue when Cactus is closed. */
class Downloads(private val context: Context) {
    private val manager = context.getSystemService(DownloadManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val retries by lazy { DownloadRetries(context) }
    /** Keeps the list whole while a download starts again, which gives it a new number. */
    private val lock = Mutex()
    private val replaced = ConcurrentHashMap<Long, Long>()

    /** Returns the number of the download, or null when the download manager is turned off or refuses the file. */
    suspend fun start(download: DownloadRequest): Long? = withContext(Dispatchers.IO) {
        lock.withLock { enqueue(download, restarts = 0) }
    }

    /** Starts a failed download again from the beginning. False when that is not possible. */
    suspend fun retry(id: Long): Boolean = withContext(Dispatchers.IO) {
        lock.withLock { retries[id]?.let { restart(id, it.request, restarts = 0) } != null }
    }

    /** Forgets the addresses and cookies of unfinished downloads. They go on, but can't start again. */
    suspend fun forgetRequests() = withContext(Dispatchers.IO) { lock.withLock { retries.keepOnly(emptySet()) } }

    /** The number that the download [id] has now. */
    fun currentId(id: Long): Long = generateSequence(id) { replaced[it] }.last()

    private fun restart(id: Long, request: DownloadRequest, restarts: Int): Long? {
        // First, because this also deletes what is left of the file, and the new one gets the same name
        manager.remove(id)
        retries.remove(id)
        return enqueue(request, restarts)?.also { replaced[id] = it }
    }

    private fun enqueue(download: DownloadRequest, restarts: Int): Long? =
        try {
            val request = DownloadManager.Request(download.url.toUri())
                .setTitle(download.fileName)
                .setMimeType(download.mimeType)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, download.fileName)
            download.cookies?.let { request.addRequestHeader("Cookie", it) }
            download.userAgent?.let { request.addRequestHeader("User-Agent", it) }
            // Only the site, like browsers do for links to other sites
            download.pageUrl?.toUri()?.let { page ->
                if (page.host != null) request.addRequestHeader("Referer", "${page.scheme}://${page.encodedAuthority}/")
            }
            manager.enqueue(request).also { retries[it] = Retry(download, restarts) }
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IllegalStateException) {
            null
        } catch (_: SecurityException) {
            null
        }

    /** Writes a file that a page made, and adds it to the list. Returns null when that failed. */
    suspend fun save(download: DownloadRequest, content: PageContent, onProgress: (Long) -> Unit): Long? =
        withContext(Dispatchers.IO) {
            var file: File? = null
            var id: Long? = null
            try {
                val target = newFile(download.fileName)
                file = target
                target.outputStream().use { content.writeTo(it, onProgress) }
                @Suppress("DEPRECATION") // The only way to keep these files in one list with the others
                id = manager.addCompletedDownload(
                    target.name, target.name, true, download.mimeType?.ifEmpty { null } ?: "application/octet-stream",
                    target.path, target.length(), true
                )
            } catch (_: IOException) {
            } catch (_: IllegalArgumentException) {
            } catch (_: IllegalStateException) {
            } catch (_: SecurityException) {
            } finally {
                if (id == null) file?.delete()
            }
            id
        }

    /** An empty file in the Downloads folder. Adds a number when [name] is taken. */
    private fun newFile(name: String): File {
        val folder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        folder.mkdirs()
        val base = name.substringBeforeLast('.')
        val ending = name.removePrefix(base)
        for (number in 0..999) {
            val file = File(folder, if (number == 0) name else "$base ($number)$ending")
            if (file.createNewFile()) return file
        }
        throw IOException("No free name")
    }

    /** Newest first. Android only shows an app its own downloads. Those whose connection broke start again. */
    suspend fun list(): List<DownloadItem> = withContext(Dispatchers.IO) {
        lock.withLock {
            val failures = mutableMapOf<Long, Int>()
            val items = query(failures).map { item ->
                if (item.status != DownloadItem.Status.FAILED) return@map item
                val retry = retries[item.id] ?: return@map item
                val id = if (DownloadRetries.shouldRestart(failures.getValue(item.id), retry.restarts)) {
                    restart(item.id, retry.request, retry.restarts + 1)
                } else null
                if (id == null) item.copy(canRetry = true)
                else item.copy(id = id, status = DownloadItem.Status.WAITING, received = 0)
            }
            retries.keepOnly(items.filter { it.status != DownloadItem.Status.DONE }.map { it.id }.toSet())
            // A download that didn't begin yet has no reason of its own
            val offline = connectivity.activeNetwork == null
            items.sortedByDescending { it.id }.map {
                if (offline && it.status == DownloadItem.Status.WAITING) it.copy(pause = DownloadItem.Pause.INTERNET) else it
            }
        }
    }

    /** Puts the reasons of failed downloads into [failures]. */
    private fun query(failures: MutableMap<Long, Int>): List<DownloadItem> {
        val items = mutableListOf<DownloadItem>()
        manager.query(DownloadManager.Query())?.use { rows ->
            val id = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
            val title = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)
            val status = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
            val received = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val total = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val type = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE)
            val reason = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)
            while (rows.moveToNext()) {
                items += DownloadItem(
                    id = rows.getLong(id),
                    name = rows.getString(title).orEmpty(),
                    status = when (rows.getInt(status)) {
                        DownloadManager.STATUS_SUCCESSFUL -> DownloadItem.Status.DONE
                        DownloadManager.STATUS_FAILED -> DownloadItem.Status.FAILED
                        DownloadManager.STATUS_RUNNING -> DownloadItem.Status.RUNNING
                        else -> DownloadItem.Status.WAITING
                    },
                    received = rows.getLong(received),
                    total = rows.getLong(total),
                    mimeType = rows.getString(type),
                    pause = if (rows.getInt(status) != DownloadManager.STATUS_PAUSED) null else when (rows.getInt(reason)) {
                        DownloadManager.PAUSED_WAITING_FOR_NETWORK -> DownloadItem.Pause.INTERNET
                        DownloadManager.PAUSED_WAITING_TO_RETRY -> DownloadItem.Pause.RETRY
                        else -> null
                    }
                )
                if (items.last().status == DownloadItem.Status.FAILED) failures[items.last().id] = rows.getInt(reason)
            }
        }
        return items
    }

    /** Stops the download if it is running, and deletes its file. */
    suspend fun delete(id: Long) {
        withContext(Dispatchers.IO) {
            lock.withLock {
                val file = fileOf(id)
                manager.remove(id)
                retries.remove(id)
                // Some phones only forget the download and leave its file
                file?.delete()
            }
        }
    }

    private fun fileOf(id: Long): File? =
        manager.query(DownloadManager.Query().setFilterById(id))?.use { row ->
            if (!row.moveToFirst()) return null
            val address = row.getString(row.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))?.toUri()
            address?.takeIf { it.scheme == "file" }?.path?.let(::File)
        }

    /** False when no app can open the file. */
    fun open(item: DownloadItem, from: Context): Boolean {
        // Installing needs a permission Cactus doesn't ask for, so Android's own list handles APKs
        val intent = if (item.mimeType == APK) {
            Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
        } else {
            val file = manager.getUriForDownloadedFile(item.id) ?: return false
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(file, item.mimeType ?: context.contentResolver.getType(file) ?: "*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            from.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    private companion object {
        const val APK = "application/vnd.android.package-archive"
    }
}
