package com.boufnar.cactus

import android.app.Application
import android.app.UiModeManager
import android.os.Build
import com.boufnar.cactus.adblock.AdBlocker
import com.boufnar.cactus.data.Appearance
import com.boufnar.cactus.data.BrowserDatabase
import com.boufnar.cactus.data.SettingsStore
import com.boufnar.cactus.engine.Downloads
import com.boufnar.cactus.update.AppUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class CactusApp : Application() {
    /** For saving things that must not stop when the screen closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val database by lazy { BrowserDatabase.open(this) }
    val settings by lazy { SettingsStore(this) }
    val downloads by lazy { Downloads(this) }
    val icons by lazy { SiteIcons(this, scope) }
    val updater by lazy { AppUpdater(this) }
    val adBlocker by lazy { AdBlocker(this, scope) }

    override fun onCreate() {
        super.onCreate()
        scope.launch(Dispatchers.IO) { updater.deleteOld() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) scope.launch {
            // Android keeps this too, so the start screen has the right color. On older versions, the activity does it.
            settings.appearance.distinctUntilChanged().collect {
                getSystemService(UiModeManager::class.java).setApplicationNightMode(
                    when (it) {
                        Appearance.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                        Appearance.LIGHT -> UiModeManager.MODE_NIGHT_NO
                        Appearance.DARK -> UiModeManager.MODE_NIGHT_YES
                    }
                )
            }
        }
        scope.launch {
            settings.blocking.distinctUntilChanged().collect {
                adBlocker.apply(AdBlocker.Settings(it.enabled, it.allowedSites))
                adBlocker.updateIfOld()
            }
        }
    }
}
