package com.boufnar.cactus.ui

import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isInvisible
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boufnar.cactus.BrowserViewModel
import com.boufnar.cactus.adblock.AdBlocker
import com.boufnar.cactus.engine.BrowserEngine
import com.boufnar.cactus.engine.FullscreenView
import com.boufnar.cactus.engine.TabInfo

enum class Screen { BROWSER, ADDRESS, TABS, BOOKMARKS, HISTORY, DOWNLOADS, SETTINGS }

@Composable
fun BrowserApp(viewModel: BrowserViewModel) {
    val engine = viewModel.engine
    val state by engine.state.collectAsStateWithLifecycle()
    val fullscreen by engine.fullscreen.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val blocking by viewModel.blocking.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(Screen.BROWSER) }
    var showShield by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    // Null only for a moment at launch, while the tabs load
    val tab = state.current

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(
                if (message.argument == null) resources.getString(message.text)
                else resources.getString(message.text, message.argument)
            )
        }
    }

    fun openPage(url: String) {
        engine.load(url)
        screen = Screen.BROWSER
    }

    val canGoBack = tab != null && (tab.canGoBack || state.tabs.any { it.id == tab.parentId })
    BackHandler(enabled = screen == Screen.BROWSER && canGoBack) { engine.goBack() }
    BackHandler(enabled = screen != Screen.BROWSER) { screen = Screen.BROWSER }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        if (tab != null) {
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .imePadding()
            ) {
                Box(Modifier.weight(1f)) {
                    val error = tab.error
                    when {
                        tab.isStartPage -> StartPage(bookmarks, onOpen = ::openPage)
                        error != null -> ErrorPage(error, onRetry = engine::reload)
                        else -> WebPage(engine, tab, visible = screen == Screen.BROWSER)
                    }
                }
                Toolbar(
                    tab = tab,
                    tabCount = state.tabs.size,
                    canGoBack = canGoBack,
                    bookmarked = bookmarks.any { it.url == tab.url },
                    blockingHere = blocking.enabled && !AdBlocker.isAllowed(tab.url, blocking.allowedSites),
                    onShield = { showShield = true },
                    onAddress = { screen = Screen.ADDRESS },
                    onBack = { engine.goBack() },
                    onForward = engine::goForward,
                    onReload = engine::reload,
                    onStop = engine::stop,
                    onNewTab = { engine.newTab() },
                    onToggleBookmark = { viewModel.toggleBookmark(tab) },
                    onOpen = { screen = it }
                )
            }
        }

        when (screen) {
            Screen.BROWSER -> Unit
            Screen.ADDRESS -> AddressEditor(
                url = tab?.url.orEmpty(),
                suggest = viewModel::suggestions,
                onGo = {
                    viewModel.openTyped(it)
                    screen = Screen.BROWSER
                },
                onClose = { screen = Screen.BROWSER }
            )
            Screen.TABS -> TabsScreen(
                state = state,
                onSelect = {
                    engine.select(it)
                    screen = Screen.BROWSER
                },
                onCloseTab = engine::close,
                onCloseAll = {
                    engine.closeAll()
                    screen = Screen.BROWSER
                },
                onNewTab = {
                    engine.newTab()
                    screen = Screen.BROWSER
                },
                onClose = { screen = Screen.BROWSER }
            )
            Screen.BOOKMARKS -> BookmarksScreen(
                bookmarks, ::openPage, viewModel::deleteBookmark, onClose = { screen = Screen.BROWSER }
            )
            Screen.HISTORY -> HistoryScreen(
                viewModel::history, ::openPage, viewModel::deleteHistory, onClose = { screen = Screen.BROWSER }
            )
            Screen.DOWNLOADS -> DownloadsScreen(viewModel, onClose = { screen = Screen.BROWSER })
            Screen.SETTINGS -> SettingsScreen(viewModel, onClose = { screen = Screen.BROWSER })
        }

        // Above the toolbar, so messages don't cover its buttons
        val bottom = if (screen == Screen.BROWSER) 112.dp else 0.dp
        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = bottom)
        )

        fullscreen?.let { FullscreenVideo(it, onExit = engine::exitFullscreen) }
    }

    if (showShield && tab != null && !tab.isStartPage) {
        ShieldDialog(
            tab,
            blocking,
            onBlockHere = { viewModel.setBlockingOnSite(tab.url, it) },
            onSettings = {
                showShield = false
                screen = Screen.SETTINGS
            },
            onClose = { showShield = false }
        )
    }
    Prompts(viewModel)
}

@Composable
private fun WebPage(engine: BrowserEngine, tab: TabInfo, visible: Boolean) {
    AndroidView(
        factory = ::FrameLayout,
        modifier = Modifier.fillMaxSize(),
        onRelease = FrameLayout::removeAllViews
    ) { frame ->
        // Otherwise cursor handles float above the other screens, and screen readers still find the page
        frame.isInvisible = !visible
        // Reading the generation runs this again when the tab gets a new WebView
        val view = if (tab.generation > 0) engine.viewOf(tab.id) else null
        if (view == null) {
            frame.removeAllViews()
        } else if (view.parent !== frame) {
            frame.removeAllViews()
            (view.parent as? FrameLayout)?.removeView(view)
            frame.addView(view)
        }
    }
}

@Composable
private fun FullscreenVideo(fullscreen: FullscreenView, onExit: () -> Unit) {
    val window = LocalActivity.current?.window
    BackHandler(onBack = onExit)
    DisposableEffect(fullscreen) {
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    AndroidView(
        factory = ::FrameLayout,
        modifier = Modifier.fillMaxSize().background(Color.Black),
        onRelease = FrameLayout::removeAllViews
    ) { frame ->
        if (fullscreen.view.parent !== frame) {
            frame.removeAllViews()
            (fullscreen.view.parent as? FrameLayout)?.removeView(fullscreen.view)
            frame.addView(fullscreen.view)
        }
    }
}
