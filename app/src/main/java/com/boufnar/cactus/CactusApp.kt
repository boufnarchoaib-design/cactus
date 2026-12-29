package com.boufnar.cactus

import android.app.Application
import com.boufnar.cactus.data.BrowserDatabase
import com.boufnar.cactus.data.SettingsStore
import com.boufnar.cactus.engine.Downloads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class CactusApp : Application() {
    /** For saving things that must not stop when the screen closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val database by lazy { BrowserDatabase.open(this) }
    val settings by lazy { SettingsStore(this) }
    val downloads by lazy { Downloads(this) }
}
