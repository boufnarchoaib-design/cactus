package com.boufnar.cactus.ui

import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isInvisible
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boufnar.cactus.BrowserViewModel
import com.boufnar.cactus.R
import com.boufnar.cactus.adblock.AdBlocker
import com.boufnar.cactus.engine.BrowserEngine
import com.boufnar.cactus.engine.FullscreenView
import com.boufnar.cactus.engine.TabInfo
import com.boufnar.cactus.glass.Springs
import com.boufnar.cactus.glass.backdropSource
import com.boufnar.cactus.glass.glass
import com.boufnar.cactus.glass.rememberBackdrop
import com.boufnar.cactus.glass.rememberGlassLevel
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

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
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val backdrop = rememberBackdrop()
    val glassOn by viewModel.glass.collectAsStateWithLifecycle()
    val glassLevel = rememberGlassLevel(glassOn)
    val glassColor = MaterialTheme.colorScheme.surfaceContainer
    val scroll = remember(density) { ToolbarScroll(with(density) { 24.dp.toPx() }) }
    val touchExploration = rememberTouchExploration()
    var showMenu by remember { mutableStateOf(false) }
    var toolbarHeight by remember { mutableIntStateOf(0) }
    var height by remember { mutableIntStateOf(0) }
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
    BackHandler(enabled = showMenu) { showMenu = false }
    BackHandler(enabled = screen != Screen.BROWSER) { screen = Screen.BROWSER }

    // Pages that scroll run on behind the glass. Others end above it, so it can't cover their buttons.
    var runsBehind by remember(tab?.id) { mutableStateOf(false) }
    LaunchedEffect(tab?.id, tab?.url) { scroll.show() }
    LaunchedEffect(tab?.id, height) {
        var before = false
        while (tab != null) {
            // A page as tall as the screen would otherwise switch back and forth
            val now = height > 0 && engine.pageHeightOf(tab.id) > height + toolbarHeight / 4
            if (now == before && now != runsBehind) {
                runsBehind = now
                if (!now) scroll.show()
            }
            before = now
            delay(300)
        }
    }
    val behind = runsBehind && tab?.error == null && tab?.isStartPage == false
    val typing by remember(density) { derivedStateOf { ime.getBottom(density) > 0 } }
    LaunchedEffect(typing, tab?.id) {
        if (!typing || screen != Screen.BROWSER) return@LaunchedEffect
        // The page only has its smaller size when the keyboard has stopped moving
        delay(400)
        engine.revealFocus()
    }
    val hideToolbar = typing || behind && scroll.hidden && !showMenu && !touchExploration
    val toolbarShift by animateFloatAsState(if (hideToolbar) 1f else 0f, Springs.calm(), label = "toolbar")

    // A tab slides in from the side it has in the list
    val arrival = remember { Animatable(0f) }
    var lastIndex by remember { mutableIntStateOf(-1) }
    LaunchedEffect(state.currentId) {
        val index = state.tabs.indexOfFirst { it.id == state.currentId }
        if (lastIndex >= 0 && index >= 0) {
            arrival.snapTo(if (index >= lastIndex) 1f else -1f)
            lastIndex = index
            arrival.animateTo(0f, Springs.lively())
        }
        lastIndex = index
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        if (tab != null) {
            val toolbarSpace = with(density) { toolbarHeight.toDp() }
            Box(
                Modifier
                    .fillMaxSize()
                    .backdropSource(backdrop)
                    .background(MaterialTheme.colorScheme.surface)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .imePadding()
                    .onSizeChanged { height = it.height }
                    .padding(bottom = if (behind || typing || tab.isStartPage) 0.dp else toolbarSpace)
                    .graphicsLayer {
                        translationX = arrival.value * size.width * 0.25f
                        alpha = 1f - abs(arrival.value).coerceIn(0f, 1f)
                    }
            ) {
                val error = tab.error
                when {
                    tab.isStartPage -> StartPage(bookmarks, bottomSpace = toolbarSpace, onOpen = ::openPage)
                    error != null -> ErrorPage(error, onRetry = engine::reload)
                    else -> WebPage(engine, tab, visible = screen == Screen.BROWSER, onScroll = scroll::onScroll)
                }
            }
            if (showMenu) {
                Box(
                    Modifier.fillMaxSize().clickable(
                        interactionSource = null,
                        indication = null,
                        onClickLabel = stringResource(R.string.close_menu)
                    ) { showMenu = false }
                )
            }
            AnimatedVisibility(
                visible = showMenu,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = 12.dp, bottom = 128.dp),
                enter = scaleIn(Springs.lively(), 0.6f, TransformOrigin(0.9f, 1f)) + fadeIn(Springs.calm()),
                exit = scaleOut(Springs.calm(), 0.8f, TransformOrigin(0.9f, 1f)) + fadeOut(Springs.calm())
            ) {
                MainMenu(
                    modifier = Modifier.glass(backdrop, glassLevel, glassColor, 24.dp),
                    tab = tab,
                    bookmarked = bookmarks.any { it.url == tab.url },
                    onToggleBookmark = {
                        showMenu = false
                        viewModel.toggleBookmark(tab)
                    },
                    onOpen = {
                        showMenu = false
                        screen = it
                    }
                )
            }
            if (toolbarShift < 0.99f) Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset { IntOffset(0, (toolbarShift * toolbarHeight).roundToInt()) }
                    .onSizeChanged { toolbarHeight = it.height }
                    .windowInsetsPadding(
                        WindowInsets.systemBars.union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .widthIn(max = 560.dp)
            ) {
                Toolbar(
                    modifier = Modifier.glass(backdrop, glassLevel, glassColor, 30.dp),
                    tab = tab,
                    tabCount = state.tabs.size,
                    canGoBack = canGoBack,
                    blockingHere = blocking.enabled && !AdBlocker.isAllowed(tab.url, blocking.allowedSites),
                    onShield = { showShield = true },
                    onAddress = { screen = Screen.ADDRESS },
                    onBack = { engine.goBack() },
                    onForward = engine::goForward,
                    onReload = engine::reload,
                    onStop = engine::stop,
                    onNewTab = { engine.newTab() },
                    onMenu = { showMenu = !showMenu },
                    onTabs = { screen = Screen.TABS }
                )
            }
        }

        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                (slideInVertically(Springs.lively()) { it / 8 } + fadeIn(Springs.calm()))
                    .togetherWith(slideOutVertically(Springs.calm()) { it / 8 } + fadeOut(Springs.calm()))
            },
            label = "screen"
        ) { shown -> when (shown) {
            // Must fill the screen, or the others would animate their size
            Screen.BROWSER -> Spacer(Modifier.fillMaxSize())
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
        } }

        // Above the toolbar, so messages don't cover its buttons
        val bottom = if (screen == Screen.BROWSER) 124.dp else 0.dp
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
private fun WebPage(engine: BrowserEngine, tab: TabInfo, visible: Boolean, onScroll: (Int, Int) -> Unit) {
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
            view.setOnScrollChangeListener { _, _, y, _, oldY -> onScroll(y, oldY) }
        }
    }
}

/** True while a screen reader is on. Its users can't scroll to bring the toolbar back. */
@Composable
private fun rememberTouchExploration(): Boolean {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(AccessibilityManager::class.java) }
    var on by remember { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { on = it }
        manager.addTouchExplorationStateChangeListener(listener)
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    return on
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
