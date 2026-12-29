package com.boufnar.cactus.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

class Release(val version: String, val url: String, val size: Long)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    class Available(val release: Release) : UpdateState
    class Downloading(val version: String, val percent: Int) : UpdateState
    /** Android has taken over and asks the user. */
    class Installing(val release: Release) : UpdateState
    /** With a [release], only its installation failed. */
    class Failed(val release: Release?) : UpdateState
}

/**
 * Updates the app from its GitHub releases, and only when the user asks for it.
 * Google Play doesn't allow this, so it has to go before Cactus is published there.
 */
class AppUpdater(private val context: Context) {
    private val busy = Mutex()
    private val folder = File(context.cacheDir, "updates")
    private val installed = info(context)

    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** Other builds, such as the debug app, have a different name and can't be updated by a release. */
    val supported = context.packageName == RELEASE_PACKAGE

    /** Looks for a newer release. */
    suspend fun check() {
        if (!supported || !busy.tryLock()) return
        try {
            _state.value = UpdateState.Checking
            val release = withContext(Dispatchers.IO) { latest() }
            _state.value = if (release != null && Versions.isNewer(release.version, installed.versionName.orEmpty())) {
                UpdateState.Available(release)
            } else {
                UpdateState.UpToDate
            }
        } catch (_: IOException) {
            _state.value = UpdateState.Failed(null)
        } finally {
            busy.unlock()
        }
    }

    /** Downloads [release] and hands it to Android, which asks the user before it installs anything. */
    suspend fun install(release: Release) {
        if (!busy.tryLock()) return
        try {
            _state.value = UpdateState.Downloading(release.version, 0)
            withContext(Dispatchers.IO) {
                val apk = download(release)
                if (!isOurs(apk)) {
                    apk.delete()
                    throw IOException("Not signed by the author of Cactus")
                }
                _state.value = UpdateState.Installing(release)
                startInstall(apk)
            }
        } catch (_: IOException) {
            _state.value = UpdateState.Failed(release)
        } catch (e: CancellationException) {
            _state.value = UpdateState.Available(release)
            throw e
        } finally {
            busy.unlock()
        }
    }

    /** Downloads that were installed or given up. */
    fun deleteOld() {
        folder.deleteRecursively()
    }

    private fun latest(): Release? {
        val connection = open(LATEST)
        try {
            if (connection.responseCode == 404) return null
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val files = root.getJSONArray("assets")
            val apk = (0 until files.length()).map(files::getJSONObject)
                .find { it.getString("name").endsWith(".apk") } ?: return null
            val url = apk.getString("browser_download_url")
            if (!url.startsWith("https://")) return null
            return Release(root.getString("tag_name").removePrefix("v"), url, apk.getLong("size"))
        } catch (e: JSONException) {
            throw IOException("Unreadable release", e)
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "Cactus-Android")
    }

    private fun download(release: Release): File {
        folder.mkdirs()
        val target = File(folder, "cactus.apk")
        val connection = open(release.url)
        try {
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        done += count
                        if (done > release.size) throw IOException("Larger than announced")
                        _state.value = UpdateState.Downloading(release.version, (done * 100 / release.size).toInt())
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        if (target.length() != release.size) throw IOException("Incomplete download")
        return target
    }

    /** Android checks the signature again. This only gives a clear answer before the user is asked. */
    private fun isOurs(apk: File): Boolean {
        val new = context.packageManager.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return false
        val signers = new.signingInfo?.apkContentsSigners?.toSet()
        return new.packageName == context.packageName && !signers.isNullOrEmpty() &&
            signers == installed.signingInfo?.apkContentsSigners?.toSet() &&
            PackageInfoCompat.getLongVersionCode(new) > PackageInfoCompat.getLongVersionCode(installed)
    }

    private fun startInstall(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("cactus.apk", 0, apk.length()).use { output ->
                    apk.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                // Android adds its answer to this intent, so it has to be mutable
                val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val answer = PendingIntent.getBroadcast(
                    context, 0, Intent(context, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or mutable
                )
                session.commit(answer.intentSender)
            }
        } catch (e: RuntimeException) {
            installer.abandonSession(id)
            throw IOException("Can't start the installation", e)
        }
    }

    /** Receives Android's answers about an installation. */
    class InstallReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val release = (_state.value as? UpdateState.Installing)?.release
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_SUCCESS -> Unit
                PackageInstaller.STATUS_PENDING_USER_ACTION ->
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                        ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                // The user said no
                PackageInstaller.STATUS_FAILURE_ABORTED -> _state.value = release?.let(UpdateState::Available) ?: UpdateState.Idle
                else -> _state.value = UpdateState.Failed(release)
            }
        }
    }

    private companion object {
        const val RELEASE_PACKAGE = "com.boufnar.cactus"
        const val LATEST = "https://api.github.com/repos/ch-b-dev/cactus/releases/latest"

        // Shared with the receiver, which Android creates by itself
        val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)

        fun info(context: Context): PackageInfo =
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    }
}
