package com.boufnar.cactus.engine

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.os.Environment
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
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
    val content: PageContent? = null
)

data class DownloadItem(
    val id: Long,
    val name: String,
    val status: Status,
    val received: Long,
    /** -1 when unknown. */
    val total: Long,
    val mimeType: String?
) {
    enum class Status { WAITING, RUNNING, DONE, FAILED }
}

/** Downloads run in Android's own download manager, so they continue when Cactus is closed. */
class Downloads(private val context: Context) {
    private val manager = context.getSystemService(DownloadManager::class.java)

    /** Returns the number of the download, or null when the download manager is turned off or refuses the file. */
    suspend fun start(download: DownloadRequest): Long? = withContext(Dispatchers.IO) {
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
            manager.enqueue(request)
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IllegalStateException) {
            null
        } catch (_: SecurityException) {
            null
        }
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

    /** Newest first. Android only shows an app its own downloads. */
    suspend fun list(): List<DownloadItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<DownloadItem>()
        manager.query(DownloadManager.Query())?.use { rows ->
            val id = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
            val title = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)
            val status = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
            val received = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val total = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val type = rows.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE)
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
                    mimeType = rows.getString(type)
                )
            }
        }
        items.sortedByDescending { it.id }
    }

    /** Stops the download if it is running, and deletes its file. */
    suspend fun delete(id: Long) {
        withContext(Dispatchers.IO) {
            val file = fileOf(id)
            manager.remove(id)
            // Some phones only forget the download and leave its file
            file?.delete()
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
