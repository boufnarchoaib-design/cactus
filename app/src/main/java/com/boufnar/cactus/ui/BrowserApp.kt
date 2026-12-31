package com.boufnar.cactus.ui

import android.app.Activity
import android.graphics.Bitmap
import android.print.PrintManager
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isInvisible
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boufnar.cactus.BrowserViewModel
import com.boufnar.cactus.R
import com.boufnar.cactus.adblock.AdBlocker
import com.boufnar.cactus.data.Appearance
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

enum class Screen { BROWSER, ADDRESS, TABS, BOOKMARKS, HISTORY, DOWNLOADS, YOU, SETTINGS }

/** The screens that keep the navigation bar. */
private val withNavBar = setOf(Screen.BROWSER, Screen.TABS, Screen.YOU)

@Composable
fun BrowserApp(viewModel: BrowserViewModel) {
    val engine = viewModel.engine
    val state by engine.state.collectAsStateWithLifecycle()
    val fullscreen by engine.fullscreen.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val blocking by viewModel.blocking.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(Screen.BROWSER) }
    var showShield by rememberSaveable { mutableStateOf(false) }
    var chooseColor by rememberSaveable { mutableStateOf(false) }
    val accent by viewModel.accent.collectAsStateWithLifecycle()
    val downloading by viewModel.downloadProgress.collectAsStateWithLifecycle(null)
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val backdrop = rememberBackdrop()
    val glassOn by viewModel.glass.collectAsStateWithLifecycle()
    val glassLevel = rememberGlassLevel(glassOn)
    val welcomed by viewModel.welcomed.collectAsStateWithLifecycle()
    val scroll = remember(density) { ToolbarScroll(with(density) { 24.dp.toPx() }) }
    val touchExploration = rememberTouchExploration()
    var showMenu by remember { mutableStateOf(false) }
    val activity = LocalActivity.current
    val history by remember { viewModel.history("") }.collectAsStateWithLifecycle(emptyList())
    // Screens that were opened from Tabs or You go back there
    var cameFrom by rememberSaveable { mutableStateOf(Screen.BROWSER) }
    val inset = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues().calculateBottomPadding()
    var height by remember { mutableIntStateOf(0) }
    // Null only for a moment at launch, while the tabs load
    val tab = state.current
    val isPrivate = tab?.isPrivate == true
    // The bars of private tabs are violet, to tell them apart
    val glassColor = when {
        !isPrivate -> MaterialTheme.colorScheme.surfaceContainer
        isSystemInDarkTheme() -> Color(0xFF33234F)
        else -> Color(0xFFE3D5FA)
    }
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()
    val wallpaper by viewModel.wallpaper.collectAsStateWithLifecycle()
    val homeList = rememberLazyListState()
    var showPrivateTabs by rememberSaveable { mutableStateOf(false) }
    // Keeps private pages out of screenshots and of the pictures in Android's list of recent apps
    val secret = isPrivate || screen == Screen.TABS && showPrivateTabs
    val privateLocked by viewModel.privateLocked.collectAsStateWithLifecycle()
    val locked = privateLocked && secret
    var finding by remember(tab?.id, tab?.url) { mutableStateOf(false) }
    val found by engine.found.collectAsStateWithLifecycle()
    LaunchedEffect(finding) { if (!finding) engine.stopFind() }
    LaunchedEffect(secret) {
        if (secret) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                if (message.argument == null) resources.getString(message.text)
                else resources.getString(message.text, message.argument),
                actionLabel = message.button?.let(resources::getString),
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) message.onButton()
        }
    }

    LaunchedEffect(Unit) {
        for (request in viewModel.showUpdate) {
            showMenu = false
            screen = Screen.SETTINGS
        }
    }

    /** Keeps a picture of the page for the list of tabs, just before something covers it. */
    fun keepPreview() {
        val shown = state.current ?: return
        if (screen != Screen.BROWSER || shown.isStartPage || !shown.committed || shown.error != null || showMenu) return
        takePreview(activity?.window ?: return) { viewModel.setPreview(shown, it) }
    }

    fun open(next: Screen) {
        keepPreview()
        showMenu = false
        if (next == Screen.TABS) showPrivateTabs = isPrivate
        cameFrom = if (screen in withNavBar && (next == Screen.TABS || next !in withNavBar)) screen else Screen.BROWSER
        screen = next
    }

    fun close() {
        screen = cameFrom
        cameFrom = Screen.BROWSER
    }

    LaunchedEffect(Unit) {
        viewModel.linksOpened.collect {
            showMenu = false
            screen = Screen.BROWSER
            cameFrom = Screen.BROWSER
        }
    }

    fun openPage(url: String) {
        engine.load(url)
        screen = Screen.BROWSER
    }

    val canGoBack = tab != null && (tab.canGoBack || state.tabs.any { it.id == tab.parentId })
    val tabCount = state.tabs.count { it.isPrivate == isPrivate }
    // The first page of a tab was opened from the home page
    val canGoHome = tab != null && !tab.isStartPage && !canGoBack && !viewModel.isFromOutside(tab.id)
    fun goBack() {
        if (canGoHome) {
            keepPreview()
            engine.goHome()
        } else {
            engine.goBack()
        }
    }
    BackHandler(enabled = screen == Screen.BROWSER && (canGoBack || canGoHome)) { goBack() }
    BackHandler(enabled = finding && screen == Screen.BROWSER) { finding = false }
    BackHandler(enabled = showMenu) { showMenu = false }
    BackHandler(enabled = screen != Screen.BROWSER) { close() }

    // Pages that scroll run on behind the glass. Others end above it, so it can't cover their buttons.
    var runsBehind by remember(tab?.id) { mutableStateOf(false) }
    LaunchedEffect(tab?.id, tab?.url, tab?.desktop, screen) { scroll.show() }
    val onPage = screen == Screen.BROWSER && tab?.isStartPage == false
    val navSpace = inset + BAR_GAP + NAV_HEIGHT
    val pageSpace = navSpace + BAR_GAP + ADDRESS_HEIGHT
    val pageSpacePx = with(density) { pageSpace.roundToPx() }
    LaunchedEffect(tab?.id, height) {
        var before = false
        while (tab != null) {
            // A page as tall as the screen would otherwise switch back and forth
            val now = height > 0 && engine.pageHeightOf(tab.id) > height + pageSpacePx / 4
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
        if (!typing || finding || screen != Screen.BROWSER) return@LaunchedEffect
        // The page only has its smaller size when the keyboard has stopped moving
        delay(400)
        engine.revealFocus()
    }
    val hideToolbar = screen !in withNavBar || screen == Screen.BROWSER && typing
    // Leaves only a round search button
    val collapseToolbar = scroll.hidden && !showMenu && !touchExploration && (behind || !onPage)
    val addressShift by animateFloatAsState(if (collapseToolbar) 1f else 0f, Springs.calm(), label = "address")
    val toolbarShift by animateFloatAsState(if (hideToolbar) 1f else 0f, Springs.calm(), label = "toolbar")

    val voiceSearch = rememberVoiceSearch {
        viewModel.openTyped(it)
        screen = Screen.BROWSER
        cameFrom = Screen.BROWSER
    }

    if (locked) {
        LockScreen(
            onUnlocked = viewModel::unlockPrivate,
            onNormalTabs = {
                showMenu = false
                showPrivateTabs = false
                viewModel.showNormalTab()
                screen = Screen.BROWSER
            },
            onClosePrivate = {
                showMenu = false
                showPrivateTabs = false
                screen = Screen.BROWSER
                engine.closeAll(isPrivate = true)
            }
        )
        return
    }

    // A tab slides in from the side it has in the list
    val arrival = remember { Animatable(0f) }
    val swipe = remember { TabSwipe() }
    var lastIndex by remember { mutableIntStateOf(-1) }
    LaunchedEffect(state.currentId) {
        val index = tabOrder(state.tabs, state.groups).indexOfFirst { it.id == state.currentId }
        if (lastIndex >= 0 && index >= 0) {
            arrival.snapTo(if (index >= lastIndex) 1f else -1f)
            swipe.reset()
            lastIndex = index
            arrival.animateTo(0f, Springs.lively())
        }
        lastIndex = index
    }
    fun tabBeside(step: Int) = state.current?.let { tabBeside(state.tabs, state.groups, it, step) }
    val swipeTabs: @Composable Modifier.() -> Modifier = {
        tabSwipe(
            swipe, enabled = screen == Screen.BROWSER && !showMenu && !collapseToolbar,
            // Later, the page is already on its way out
            onStart = ::keepPreview,
            hasTab = { tabBeside(it) != null },
            onSwitch = { step ->
                val next = tabBeside(step)
                if (next == null) swipe.reset() else engine.select(next.id)
            }
        )
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        // The glass shows all of this, so every screen has to be in here
        Box(
            Modifier.fillMaxSize().nestedScroll(scroll.lists).backdropSource(backdrop)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            if (tab?.isStartPage == true && !isPrivate) {
                HomeWallpaper(wallpaper, Modifier.fillMaxSize().graphicsLayer {
                    // Fades when the list comes up, which would be hard to read on it
                    val scrolled = if (homeList.firstVisibleItemIndex > 0) 1f else homeList.firstVisibleItemScrollOffset / (size.height * 0.4f)
                    alpha = 1f - scrolled.coerceIn(0f, 1f)
                })
            }
            if (tab != null) Box(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .imePadding()
                    .onSizeChanged { height = it.height }
                    .padding(bottom = if (behind || typing || tab.isStartPage) 0.dp else pageSpace)
                    .graphicsLayer {
                        translationX = (arrival.value * 0.25f + swipe.shift * 0.5f) * size.width
                        alpha = (1f - abs(arrival.value).coerceIn(0f, 1f)) * (1f - abs(swipe.shift))
                    }
            ) {
                val error = tab.error
                when {
                    tab.isStartPage -> CompositionLocalProvider(
                        LocalBottomSpace provides navSpace + 12.dp, LocalContentColor provides MaterialTheme.colorScheme.onSurface
                    ) {
                        StartPage(
                            state.tabs.filter { it.isPrivate == isPrivate }, viewModel.previews, bookmarks,
                            if (isPrivate) emptyList() else history,
                            onSearch = { open(Screen.ADDRESS) },
                            onSelectTab = engine::select,
                            onCloseTab = viewModel::closeTab,
                            onOpen = ::openPage,
                            isPrivate = isPrivate,
                            actions = { TopActions(tabCount, ::open) },
                            list = homeList
                        ) {
                            Column(
                                Modifier.widthIn(max = 600.dp).padding(horizontal = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(20.dp)
                            ) {
                                // The search is the box below
                                Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.End) { TopActions(tabCount, ::open) }
                                HomeTitle()
                                SearchBox({ open(Screen.ADDRESS) }, 64.dp, voiceSearch)
                                if (welcomed == false) WelcomeCard(viewModel::closeWelcome)
                                HomeTools(
                                    onPrivateTab = if (engine.canBePrivate) ({ engine.newTab(isPrivate = true) }) else null,
                                    onOpen = ::open
                                )
                                HomeShortcuts(shortcuts, ::openPage, viewModel::saveShortcut, viewModel::removeShortcut)
                            }
                        }
                    }
                    error != null -> ErrorPage(error, onRetry = engine::reload)
                    else -> WebPage(engine, tab, visible = screen == Screen.BROWSER, onScroll = scroll::onScroll)
                }
            }
            val screenSpace = if (screen in withNavBar) navSpace + 12.dp else inset
            CompositionLocalProvider(LocalBottomSpace provides screenSpace) { AnimatedContent(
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
                    isPrivate = isPrivate,
                    suggest = viewModel::suggestions,
                    suggestSearches = viewModel::searchSuggestions,
                    // What is said goes to the speech app, so it isn't private
                    onVoice = voiceSearch.takeUnless { isPrivate },
                    onCopied = { viewModel.showMessage(R.string.link_copied) },
                    onGo = {
                        viewModel.openTyped(it)
                        screen = Screen.BROWSER
                    },
                    onClose = ::close
                )
                Screen.TABS -> TabsScreen(
                    viewModel, state, showPrivateTabs,
                    onShowPrivate = { showPrivateTabs = it },
                    onOpen = ::open,
                    onLeave = { screen = Screen.BROWSER }
                )
                Screen.BOOKMARKS -> BookmarksScreen(
                    bookmarks, ::openPage, viewModel::deleteBookmark, onClose = ::close
                )
                Screen.HISTORY -> HistoryScreen(
                    viewModel::history, ::openPage, viewModel::deleteHistory, onClose = ::close
                )
                Screen.DOWNLOADS -> DownloadsScreen(viewModel, onClose = ::close)
                Screen.YOU -> YouScreen(
                    history, tabCount, ::openPage, ::open,
                    onDark = { viewModel.setAppearance(if (it) Appearance.DARK else Appearance.LIGHT) },
                    onColor = { chooseColor = true }
                )
                Screen.SETTINGS -> SettingsScreen(viewModel, onClose = ::close, onLeave = { screen = Screen.BROWSER })
            } } }
        }

        if (tab != null) {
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
                    .padding(end = 16.dp, bottom = pageSpace - inset + BAR_GAP),
                enter = scaleIn(Springs.lively(), 0.6f, TransformOrigin(0.9f, 1f)) + fadeIn(Springs.calm()),
                exit = scaleOut(Springs.calm(), 0.8f, TransformOrigin(0.9f, 1f)) + fadeOut(Springs.calm())
            ) {
                MainMenu(
                    modifier = Modifier.glass(backdrop, glassLevel, glassColor, 24.dp),
                    tab = tab,
                    bookmarked = bookmarks.any { it.url == tab.url },
                    onForward = {
                        showMenu = false
                        engine.goForward()
                    },
                    onShare = {
                        showMenu = false
                        activity?.let { shareLink(it, tab.url) }
                    },
                    onNewTab = {
                        keepPreview()
                        showMenu = false
                        engine.newTab()
                    },
                    onNewPrivateTab = if (!engine.canBePrivate) null else {
                        {
                            keepPreview()
                            showMenu = false
                            engine.newTab(isPrivate = true)
                        }
                    },
                    onToggleBookmark = {
                        showMenu = false
                        viewModel.toggleBookmark(tab)
                    },
                    onAddShortcut = {
                        showMenu = false
                        viewModel.addShortcut(tab)
                    },
                    onFind = {
                        showMenu = false
                        finding = true
                    },
                    onDesktop = {
                        showMenu = false
                        engine.setDesktop(!tab.desktop)
                    },
                    onPrint = {
                        showMenu = false
                        activity?.let { printPage(it, engine, tab) }
                    },
                    onOpen = ::open
                )
            }
            if (finding && onPage) FindBar(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 14.dp, vertical = BAR_GAP)
                    .widthIn(max = 560.dp)
                    .glass(backdrop, glassLevel, glassColor, ADDRESS_HEIGHT / 2),
                isPrivate = isPrivate,
                found = found,
                onFind = engine::find,
                onNext = engine::findNext,
                onClose = { finding = false }
            )
            if (toolbarShift < 0.99f) Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset { IntOffset(0, (toolbarShift * pageSpacePx).roundToInt()) }
                    .windowInsetsPadding(
                        WindowInsets.systemBars.union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(start = 14.dp, end = 14.dp, bottom = BAR_GAP)
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(BAR_GAP)
            ) {
                if (onPage && addressShift < 0.99f) AddressBar(
                    modifier = Modifier.offset { IntOffset(0, (addressShift * pageSpacePx).roundToInt()) }
                        .glass(backdrop, glassLevel, glassColor, ADDRESS_HEIGHT / 2).swipeTabs(),
                    tab = tab,
                    canGoBack = canGoBack || canGoHome,
                    blockingHere = blocking.enabled && !AdBlocker.isAllowed(tab.url, blocking.allowedSites),
                    onShield = { showShield = true },
                    onAddress = { open(Screen.ADDRESS) },
                    onBack = ::goBack,
                    onReload = engine::reload,
                    onStop = engine::stop,
                    tabCount = tabCount,
                    onTabs = { open(Screen.TABS) },
                    onMenu = { showMenu = !showMenu }
                )
                NavBar(
                    collapsed = collapseToolbar,
                    glass = { corner -> glass(backdrop, glassLevel, glassColor, corner).swipeTabs() },
                    screen = screen,
                    atHome = screen == Screen.BROWSER && tab.isStartPage,
                    onHome = {
                        keepPreview()
                        showMenu = false
                        engine.goHome()
                        screen = Screen.BROWSER
                    },
                    onOpen = ::open
                )
            }
        }

        // Above the toolbar, so messages don't cover its buttons
        val bottom = if (onPage) pageSpace - inset else if (screen in withNavBar) navSpace - inset else 0.dp
        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = bottom)
        )

        val overMessage by animateDpAsState(if (snackbar.currentSnackbarData == null) 0.dp else 64.dp, label = "overMessage")
        LaunchedEffect(screen) { if (screen == Screen.DOWNLOADS) viewModel.stopWatchingDownloads() }
        DownloadBubble(
            downloading.takeUnless { screen == Screen.DOWNLOADS },
            glass = { glass(backdrop, glassLevel, glassColor, 30.dp) },
            onClick = { open(Screen.DOWNLOADS) },
            modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding()
                .padding(end = 16.dp, bottom = bottom + 12.dp + overMessage)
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
    if (chooseColor) {
        ColorPicker(
            accent,
            onSave = {
                chooseColor = false
                viewModel.setAccent(it)
            },
            onClose = { chooseColor = false }
        )
    }
    Prompts(viewModel)
}

/** Opens Android's print screen, which can also save the page as a PDF. */
private fun printPage(activity: Activity, engine: BrowserEngine, tab: TabInfo) {
    // Android keeps the names of print jobs for a while
    val name = if (tab.isPrivate) activity.getString(R.string.app_name) else tab.title.ifBlank { displayHost(tab.url) }
    val adapter = engine.printAdapter(name) ?: return
    activity.getSystemService(PrintManager::class.java)?.print(name, adapter, null)
}

/** Copies the top of the window, where no bar covers the page. */
private fun takePreview(window: Window, onDone: (ImageBitmap) -> Unit) {
    val root = window.decorView
    val top = ViewCompat.getRootWindowInsets(root)?.getInsets(WindowInsetsCompat.Type.systemBars())?.top ?: 0
    val height = minOf(root.width, root.height - top)
    if (root.width == 0 || height <= 0) return
    val image = createBitmap(PREVIEW_WIDTH, PREVIEW_WIDTH * height / root.width, Bitmap.Config.RGB_565)
    try {
        PixelCopy.request(window, Rect(0, top, root.width, top + height), image, { result ->
            if (result == PixelCopy.SUCCESS && !isOneColor(image)) onDone(image.asImageBitmap())
        }, Handler(Looper.getMainLooper()))
    } catch (_: IllegalArgumentException) {
        // The window has nothing on it yet
    }
}

/** A page that is still loading has nothing but its background, and the logo of the site says more. */
private fun isOneColor(image: Bitmap): Boolean {
    val first = image.getPixel(0, 0)
    return (0 until image.height step 6).all { y -> (0 until image.width step 6).all { x -> image.getPixel(x, y) == first } }
}

private const val PREVIEW_WIDTH = 540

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
