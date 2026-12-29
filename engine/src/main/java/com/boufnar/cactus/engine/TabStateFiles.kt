package com.boufnar.cactus.engine

import android.os.Bundle
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Keeps each tab's back and forward list on disk, so it survives Android closing the app.
 * WebView stores it in a Bundle as plain bytes, which are written here as name and content.
 */
internal class TabStateFiles(private val folder: File) {
    // One at a time, so writes and deletes happen in the order they were asked for
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    fun write(id: Long, state: Bundle) {
        val parts = state.keySet().mapNotNull { key -> state.getByteArray(key)?.let { key to it } }
        if (parts.isEmpty() || parts.sumOf { it.second.size } > MAX_BYTES) {
            delete(id)
            return
        }
        scope.launch {
            val temporary = File(folder, "$id.tmp")
            try {
                folder.mkdirs()
                DataOutputStream(temporary.outputStream().buffered()).use { out ->
                    out.writeInt(parts.size)
                    for ((key, bytes) in parts) {
                        out.writeUTF(key)
                        out.writeInt(bytes.size)
                        out.write(bytes)
                    }
                }
                temporary.renameTo(file(id))
            } catch (_: IOException) {
                // A full disk only costs the back list. The address is saved elsewhere.
                temporary.delete()
            }
        }
    }

    fun read(id: Long): Bundle? = try {
        DataInputStream(file(id).inputStream().buffered()).use { input ->
            Bundle().apply {
                repeat(input.readInt()) {
                    val key = input.readUTF()
                    val size = input.readInt()
                    if (size !in 0..MAX_BYTES) throw IOException("Damaged tab file")
                    putByteArray(key, ByteArray(size).also(input::readFully))
                }
            }
        }
    } catch (_: IOException) {
        null
    }

    fun delete(id: Long) {
        scope.launch { file(id).delete() }
    }

    /** Deletes the files of all tabs except [ids]. */
    fun keepOnly(ids: Set<Long>) {
        scope.launch {
            folder.listFiles()?.forEach { if (it.name.toLongOrNull() !in ids) it.delete() }
        }
    }

    private fun file(id: Long) = File(folder, id.toString())

    private companion object {
        const val MAX_BYTES = 2 * 1024 * 1024
    }
}
