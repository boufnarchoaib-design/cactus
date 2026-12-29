package com.boufnar.cactus

import android.app.Application
import com.boufnar.cactus.adblock.AdBlocker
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
        scope.launch {
            settings.blocking.distinctUntilChanged().collect {
                adBlocker.apply(AdBlocker.Settings(it.enabled, it.allowedSites))
                adBlocker.updateIfOld()
            }
        }
    }
}
