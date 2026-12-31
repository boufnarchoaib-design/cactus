package com.boufnar.cactus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch

/** Android calls this when a download ended, also while Cactus is closed. Broken ones start again. */
class DownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as CactusApp
        val pending = goAsync()
        app.scope.launch {
            try {
                app.downloads.list()
            } finally {
                pending.finish()
            }
        }
    }
}
