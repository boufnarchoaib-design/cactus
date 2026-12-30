package com.boufnar.cactus

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.boufnar.cactus.data.Appearance
import com.boufnar.cactus.ui.BrowserApp
import com.boufnar.cactus.ui.CactusTheme
import com.boufnar.cactus.ui.LocalSiteIcons
import com.boufnar.cactus.ui.StartAnimation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {
    private val viewModel: BrowserViewModel by viewModels()

    /** What this activity was made with. Only used before Android 12, which can do this itself. */
    private var appearance: Appearance? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        val settings = (base.applicationContext as CactusApp).settings
        // Has to be known before anything is drawn
        val chosen = runBlocking { settings.appearance.first() }
        appearance = chosen
        if (chosen == Appearance.SYSTEM) return
        applyOverrideConfiguration(Configuration().apply {
            // Zero leaves the font size of the phone as it is
            fontScale = 0f
            uiMode = if (chosen == Appearance.DARK) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.engine.attach(this)
        appearance?.let { old ->
            lifecycleScope.launch { viewModel.appearance.collect { if (it != null && it != old) recreate() } }
        }
        // After a rotation the link was already opened
        if (savedInstanceState == null) openLink(intent)
        // Someone who opened a link wants to see the page
        val animate = savedInstanceState == null && intent.action != Intent.ACTION_VIEW
        setContent {
            var starting by remember { mutableStateOf(animate) }
            val accent by viewModel.accent.collectAsStateWithLifecycle()
            CactusTheme(accent) {
                CompositionLocalProvider(LocalSiteIcons provides viewModel.icons) { BrowserApp(viewModel) }
                if (starting) StartAnimation { starting = false }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openLink(intent)
    }

    private fun openLink(intent: Intent) {
        // Reopening Cactus from the recent apps repeats the old intent
        val repeated = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (intent.action == Intent.ACTION_VIEW && !repeated) intent.dataString?.let(viewModel::openFromOutside)
    }

    override fun onStart() {
        super.onStart()
        viewModel.onStart()
    }

    override fun onStop() {
        viewModel.onStop(rotating = isChangingConfigurations)
        super.onStop()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) viewModel.engine.trimMemory()
    }

    override fun onDestroy() {
        viewModel.engine.detach(this)
        super.onDestroy()
    }
}
