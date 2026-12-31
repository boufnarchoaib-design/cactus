package com.boufnar.cactus.engine

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebIconDatabase
import android.webkit.WebSettings
import android.print.PrintDocumentAdapter
import androidx.webkit.ScriptHandler
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.MainThread
import androidx.core.net.toUri
import androidx.webkit.ProfileStore
import androidx.webkit.URLUtilCompat
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URISyntaxException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Owns the tabs and their WebViews. The current tab is live and up to [MAX_PAUSED] others are paused.
 * Older ones keep only their back list and address, and load again when they are opened.
 */
@MainThread
class BrowserEngine(
    private val app: Context,
    private val filter: RequestFilter?,
    private val listener: EngineListener
) {
    private val _state = MutableStateFlow(BrowserState())
    val state: StateFlow<BrowserState> = _state.asStateFlow()

    private val _prompt = MutableStateFlow<Prompt?>(null)
    val prompt: StateFlow<Prompt?> = _prompt.asStateFlow()

    private val _fullscreen = MutableStateFlow<FullscreenView?>(null)
    val fullscreen: StateFlow<FullscreenView?> = _fullscreen.asStateFlow()

    private val _found = MutableStateFlow(FindResult())
    val found: StateFlow<FindResult> = _found.asStateFlow()

    /** False when this WebView can't darken pages. */
    val canDarken by lazy { WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING) }
    private var look = PageLook()
    private val scope = MainScope()

    // WebViews outlive the activity when the screen rotates, so the activity behind them is swapped
    private val context = MutableContextWrapper(app)
    private val files = TabStateFiles(File(app.noBackupFilesDir, "tabs"))
    private val pages = mutableMapOf<Long, Page>()
    private val savedStates = mutableMapOf<Long, Bundle>()
    private var nextId = 1L
    private var nextGroupId = 1L
    /** The WebView profile of the private tabs. Null until one of them opens a page. */
    private var privateProfile: String? = null
    private var clock = 0L
    private var started = false

    /** A WebView that tells how tall its page is. */
    private class PageView(context: Context, private val isPrivate: Boolean) : WebView(context) {
        val pageHeight: Int get() = computeVerticalScrollRange()
        /** Follows the font size of the phone. */
        val normalTextZoom = settings.textZoom
        var desktopScript: ScriptHandler? = null

        override fun onCreateInputConnection(info: EditorInfo): InputConnection? {
            val connection = super.onCreateInputConnection(info)
            // Asks the keyboard not to learn from what is typed here
            if (isPrivate) info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            return connection
        }
    }

    private class Page(val view: PageView) {
        val files = PageFiles(view)
        var lastUsed = 0L
        /** The address the main frame is loading, to tell its certificate errors from those of images. */
        var mainUrl = ""
        /** The page on screen, and the one that was asked for but hasn't answered yet. */
        @Volatile var shown = Load("")
        @Volatile var next: Load? = null
        val countPending = AtomicBoolean()
        /** Set until a new window has its first page, because the filter can still stop it. */
        @Volatile var popup: Popup? = null
    }

    /** Where a new window came from. */
    private class Popup(val openerId: Long, val pageUrl: String, val linkUrl: String?) {
        var shown = false
    }

    /** One visit to a page. Used on WebView's network threads too. */
    private class Load(@Volatile var url: String) {
        val blocked = AtomicInteger()
        /** Blocked addresses whose empty places in the page are still to be hidden. */
        val toHide = ConcurrentLinkedQueue<String>()
        /** True once the styles that hide ads were added. */
        var styled = false
        /** What the user refused, so a page can't ask again and again. */
        val refused = mutableSetOf<Pair<String, SitePermission>>()
    }

    init {
        filterServiceWorkers(ServiceWorkerController.getInstance())
        loadIcons()
        deleteOldPrivateData()
    }

    /** WebView only looks for the logos of sites after this old call. */
    @Suppress("DEPRECATION")
    private fun loadIcons() = WebIconDatabase.getInstance().open(app.cacheDir.path)

    // Private tabs

    /** Older versions of WebView can't keep the data of some tabs apart. */
    val canBePrivate: Boolean = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    fun isPrivate(id: Long): Boolean = tab(id)?.isPrivate == true

    @SuppressLint("RequiresFeature") // Only called for private tabs, which need canBePrivate
    private fun openPrivateProfile(): String = privateProfile ?: run {
        // A new name each time, because WebView can only delete a profile after the app was restarted
        val name = PRIVATE_PROFILE + System.currentTimeMillis()
        filterServiceWorkers(ProfileStore.getInstance().getOrCreateProfile(name).serviceWorkerController)
        privateProfile = name
        name
    }

    /** Empties the profile of the private tabs. Its last files go at the next start. */
    @SuppressLint("RequiresFeature")
    private fun deletePrivateData() {
        val name = privateProfile ?: return
        privateProfile = null
        val profile = ProfileStore.getInstance().getProfile(name) ?: return
        profile.cookieManager.removeAllCookies(null)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            WebStorageCompat.deleteBrowsingData(profile.webStorage) { }
        } else {
            profile.webStorage.deleteAllData()
        }
    }

    @SuppressLint("RequiresFeature")
    private fun deleteOldPrivateData() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return
        val store = ProfileStore.getInstance()
        for (name in store.allProfileNames.filter { it.startsWith(PRIVATE_PROFILE) }) {
            try {
                store.deleteProfile(name)
            } catch (_: IllegalStateException) {
                // Used since the app started, so it was emptied already and goes next time
            }
        }
    }

    @SuppressLint("RequiresFeature")
    private fun cookiesFor(id: Long, url: String): String? {
        val manager = if (tab(id)?.isPrivate != true) CookieManager.getInstance()
        else privateProfile?.let(ProfileStore.getInstance()::getProfile)?.cookieManager
        return manager?.getCookie(url)
    }

    // Tabs

    /** Goes to an empty tab, and only opens one when there is none. */
    fun goHome() {
        val current = _state.value.current
        if (current?.isStartPage == true) return
        val isPrivate = current?.isPrivate == true
        val empty = _state.value.tabs.lastOrNull { it.isStartPage && it.isPrivate == isPrivate }
        if (empty != null) select(empty.id) else newTab(isPrivate = isPrivate)
    }

    /** Brings back the tabs of the last session, or opens a new one. Call this once, before anything else. */
    fun restore(tabs: List<SavedTab>, currentId: Long?, groups: List<TabGroup> = emptyList()) {
        nextGroupId = (groups.maxOfOrNull { it.id } ?: 0) + 1
        nextId = (tabs.maxOfOrNull { it.id } ?: 0) + 1
        files.keepOnly(tabs.map { it.id }.toSet())
        _state.value = BrowserState(
            tabs.map { TabInfo(it.id, it.url, it.title, it.parentId, isStartPage = it.url.isEmpty(), groupId = it.groupId) },
            groups = groups
        ).withoutEmptyGroups()
        val current = tabs.find { it.id == currentId } ?: tabs.lastOrNull()
        if (current == null) newTab() else select(current.id)
    }

    /** Opens [url], or the start page when it is null. Without [isPrivate] and [group], it is like its parent. */
    fun newTab(
        url: String? = null, parentId: Long? = null, inBackground: Boolean = false,
        isPrivate: Boolean? = null, group: TabGroup? = null
    ): Long {
        val tab = addTab(parentId, isPrivate, group)
        if (!inBackground) select(tab.id)
        if (url != null) {
            // A background tab only gets its WebView when it is opened
            if (inBackground) change(tab.id) { it.copy(url = url, isStartPage = false) } else load(tab.id, url)
        }
        return tab.id
    }

    private fun addTab(parentId: Long?, isPrivate: Boolean? = null, group: TabGroup? = null): TabInfo {
        val opener = parentId?.let(::tab)
        val private = isPrivate ?: (opener?.isPrivate == true)
        check(!private || canBePrivate) { "This WebView has no private tabs" }
        val groupId = group?.id ?: opener?.groupId?.takeIf { opener.isPrivate == private }
        val tab = TabInfo(id = nextId++, parentId = parentId, isPrivate = private, groupId = groupId, desktop = opener?.desktop == true)
        _state.update { state ->
            val parent = state.tabs.indexOfFirst { it.id == parentId }
            val index = if (parent < 0) state.tabs.size else parent + 1
            state.copy(tabs = state.tabs.toMutableList().apply { add(index, tab) }).with(group)
        }
        return tab
    }

    fun select(id: Long) {
        if (tab(id) == null) return
        exitFullscreen()
        if (id != _state.value.currentId) dropPermission { true }
        _state.update { it.copy(currentId = id) }
        showCurrent()
    }

    fun close(id: Long) = close(setOf(id))

    fun close(ids: Set<Long>) {
        val before = _state.value
        val current = before.current?.takeIf { it.id in ids }
        if (current != null) exitFullscreen()
        for (id in ids) {
            destroyPage(id)
            savedStates.remove(id)
            files.delete(id)
        }
        val left = before.tabs.filter { it.id !in ids }
        _state.value = before.copy(tabs = left).withoutEmptyGroups()
        if (left.none { it.isPrivate }) deletePrivateData()
        if (current == null) return
        // The tab that opened this one, or else the nearest of the same kind
        val index = before.tabs.indexOf(current)
        val similar = left.filter { it.isPrivate == current.isPrivate }.ifEmpty { left }
        val next = left.find { it.id == current.parentId }
            ?: similar.find { before.tabs.indexOf(it) > index }
            ?: similar.lastOrNull()
        if (next == null) newTab() else select(next.id)
    }

    /** Closes the private tabs, or all others. */
    fun closeAll(isPrivate: Boolean) =
        close(_state.value.tabs.filter { it.isPrivate == isPrivate }.map { it.id }.toSet())

    // Groups

    /** A group that doesn't exist until a tab is put in it. */
    fun newGroup(name: String, color: Int) = TabGroup(nextGroupId++, name, color)

    /** Moves a tab to [group], or out of its group when that is null. */
    fun setGroup(tabId: Long, group: TabGroup?) {
        change(tabId) { it.copy(groupId = group?.id) }
        _state.update { it.with(group).withoutEmptyGroups() }
    }

    fun changeGroup(group: TabGroup) =
        _state.update { state -> state.copy(groups = state.groups.map { if (it.id == group.id) group else it }) }

    /** Keeps the tabs. */
    fun removeGroup(id: Long) = _state.update { state ->
        state.copy(tabs = state.tabs.map { if (it.groupId == id) it.copy(groupId = null) else it }).withoutEmptyGroups()
    }

    private fun BrowserState.with(group: TabGroup?): BrowserState =
        if (group == null || groups.any { it.id == group.id }) this else copy(groups = groups + group)

    private fun BrowserState.withoutEmptyGroups(): BrowserState =
        copy(groups = groups.filter { group -> tabs.any { it.groupId == group.id } })

    // The current page

    fun load(url: String) = load(_state.value.currentId, url)

    fun load(id: Long, url: String) {
        if (tab(id) == null || !AddressInput.isWebUrl(url)) return
        change(id) { it.copy(url = url, title = "", isStartPage = false, error = null, loading = true, progress = 0, committed = false) }
        val page = pages[id] ?: createPage(id)
        page.mainUrl = url
        page.view.loadUrl(url)
        if (id == _state.value.currentId) showCurrent()
    }

    fun reload() {
        val tab = _state.value.current ?: return
        val error = tab.error
        val page = pages[tab.id]
        when {
            error?.kind == PageError.Kind.CRASHED -> {
                change(tab.id) { it.copy(error = null) }
                showCurrent()
            }
            error != null -> load(error.url)
            page != null -> page.view.reload()
        }
    }

    fun stop() {
        currentPage()?.view?.stopLoading()
    }

    /** Returns to the last page, or to the tab that opened this one. False when there is neither. */
    fun goBack(): Boolean {
        val tab = _state.value.current ?: return false
        if (tab.canGoBack) {
            val view = currentPage()?.view ?: return false
            change(tab.id) { it.copy(error = null) }
            view.goBack()
            return true
        }
        if (_state.value.tabs.none { it.id == tab.parentId }) return false
        close(tab.id)
        return true
    }

    fun goForward() {
        val view = currentPage()?.view ?: return
        if (!view.canGoForward()) return
        change(_state.value.currentId) { it.copy(error = null) }
        view.goForward()
    }

    /** The WebView to put on screen for a tab. Null for start pages and suspended tabs. */
    fun viewOf(id: Long): View? = pages[id]?.view

    /** Scrolls to the text field in use, which the keyboard may have covered. */
    fun revealFocus() {
        currentPage()?.view?.evaluateJavascript("var e = document.activeElement; if (e && e.scrollIntoViewIfNeeded) e.scrollIntoViewIfNeeded()", null)
    }

    /** To be called when the filter has new rules, for pages that opened before it was ready. */
    fun hideAds() = pages.values.forEach(::hideAds)

    /** Runs at several moments, because the filter may not be ready at the first. */
    private fun hideAds(page: Page) {
        val load = page.shown
        if (load.styled || !AddressInput.isWebUrl(load.url)) return
        val style = filter?.hidingStyle(load.url) ?: return
        load.styled = true
        if (style.isNotEmpty()) page.view.evaluateJavascript(PageScripts.addStyle(style), null)
    }

    /** The height of the whole page in pixels, or 0 without a page. */
    fun pageHeightOf(id: Long): Int = pages[id]?.view?.pageHeight ?: 0

    // Prompts

    private fun ask(prompt: Prompt): Boolean = _prompt.compareAndSet(null, prompt)

    fun dismissPrompt() {
        val prompt = _prompt.value
        _prompt.value = null
        if (prompt is Prompt.ChooseFiles) prompt.answer(null)
        if (prompt is Prompt.UsePermission) prompt.answer(false)
    }

    /** Does nothing when the page took its question back meanwhile. */
    fun answerPermission(prompt: Prompt.UsePermission, allow: Boolean) {
        if (!_prompt.compareAndSet(prompt, null)) return
        if (!allow) pages[prompt.tabId]?.shown?.refused?.addAll(prompt.wants.map { prompt.site to it })
        prompt.answer(allow)
    }

    private fun askPermission(id: Long, origin: String, wants: Set<SitePermission>, source: Any?, answer: (Boolean) -> Unit) {
        val site = origin.trimEnd('/')
        val refused = pages[id]?.shown?.refused.orEmpty()
        val prompt = Prompt.UsePermission(site, wants, id, isPrivate(id), source, answer)
        // Only the page on screen may ask
        if (id != _state.value.currentId || wants.any { site to it in refused } || !ask(prompt)) answer(false)
    }

    /** Closes a question about a permission that nobody waits for anymore. */
    private fun dropPermission(which: (Prompt.UsePermission) -> Boolean) {
        val prompt = _prompt.value as? Prompt.UsePermission ?: return
        if (which(prompt) && _prompt.compareAndSet(prompt, null)) prompt.answer(false)
    }

    fun answerFiles(files: List<Uri>) {
        val prompt = _prompt.value as? Prompt.ChooseFiles ?: return
        _prompt.value = null
        // Another app must not be able to point Cactus at its own private files
        val safe = files.filter { it.scheme == "content" && it.authority?.startsWith(app.packageName) != true }
        prompt.answer(safe.toTypedArray().takeIf { it.isNotEmpty() })
    }

    fun exitFullscreen() {
        val fullscreen = _fullscreen.value ?: return
        _fullscreen.value = null
        fullscreen.callback.onCustomViewHidden()
    }

    // Lifecycle

    /** [activity] shows the dialogs and menus of web pages. */
    fun attach(activity: Context) {
        context.baseContext = activity
    }

    fun detach(activity: Context) {
        // After a rotation the new activity is already attached
        if (context.baseContext === activity) context.baseContext = app
    }

    fun onStart() {
        started = true
        pages.values.firstOrNull()?.view?.resumeTimers()
        showCurrent()
    }

    fun onStop() {
        started = false
        for ((id, page) in pages) {
            saveState(id, page)
            page.view.onPause()
        }
        // This stops the scripts of all pages, not only of this one
        pages.values.firstOrNull()?.view?.pauseTimers()
    }

    /** Gives up the paused tabs when Android is short of memory. */
    fun trimMemory() = suspendPages(keep = 0)

    fun destroy() {
        dismissPrompt()
        exitFullscreen()
        pages.keys.toList().forEach(::destroyPage)
        deletePrivateData()
        scope.cancel()
    }

    /** Deletes cookies, site data, the cache and the back lists of all tabs. */
    fun clearSiteData(done: () -> Unit) {
        savedStates.clear()
        files.keepOnly(emptySet())
        pages.values.forEach { it.view.clearHistory() }
        pages.keys.toList().forEach(::updateNavigation)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            WebStorageCompat.deleteBrowsingData(WebStorage.getInstance(), done)
            return
        }
        WebStorage.getInstance().deleteAllData()
        // The cache is shared, so any WebView can clear it
        val open = pages.values.firstOrNull()?.view
        val view = open ?: WebView(context)
        view.clearCache(true)
        if (open == null) view.destroy()
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            done()
        }
    }

    // Live and suspended pages

    private fun tab(id: Long) = _state.value.tabs.find { it.id == id }

    private fun currentPage() = pages[_state.value.currentId]

    private fun change(id: Long, transform: (TabInfo) -> TabInfo) {
        _state.update { state -> state.copy(tabs = state.tabs.map { if (it.id == id) transform(it) else it }) }
    }

    /** Makes the current tab live and pauses the others. */
    private fun showCurrent() {
        val tab = _state.value.current ?: return
        for ((id, page) in pages) if (id != tab.id) page.view.onPause()
        if (!tab.isStartPage && tab.error?.kind != PageError.Kind.CRASHED) {
            val page = pages[tab.id] ?: createPage(tab.id).also { restorePage(tab, it) }
            page.lastUsed = ++clock
            if (started) page.view.onResume()
        }
        suspendPages(keep = MAX_PAUSED)
    }

    private fun restorePage(tab: TabInfo, page: Page) {
        page.mainUrl = tab.url
        val saved = savedStates.remove(tab.id) ?: files.read(tab.id)
        // Null means this WebView version can't read what an older one saved
        if (saved == null || page.view.restoreState(saved) == null) page.view.loadUrl(tab.url)
        updateNavigation(tab.id)
    }

    private fun suspendPages(keep: Int) {
        val currentId = _state.value.currentId
        pages.entries.filter { it.key != currentId }
            .sortedByDescending { it.value.lastUsed }
            .drop(keep)
            .forEach { (id, page) ->
                saveState(id, page)
                destroyPage(id)
            }
    }

    private fun saveState(id: Long, page: Page) {
        val bundle = Bundle()
        if (page.view.saveState(bundle) == null) return
        savedStates[id] = bundle
        if (tab(id)?.isPrivate == false) files.write(id, bundle)
    }

    private fun destroyPage(id: Long) {
        val page = pages.remove(id) ?: return
        dropPermission { it.tabId == id }
        change(id) { it.copy(loading = false, canGoBack = false, canGoForward = false) }
        (page.view.parent as? ViewGroup)?.removeView(page.view)
        page.view.destroy()
    }

    private fun updateNavigation(id: Long) {
        val view = pages[id]?.view ?: return
        change(id) { it.copy(canGoBack = view.canGoBack(), canGoForward = view.canGoForward()) }
    }

    /** Requests of service workers don't belong to a WebView, so they are filtered here. */
    private fun filterServiceWorkers(controller: ServiceWorkerController) {
        if (filter == null) return
        controller.setServiceWorkerClient(object : ServiceWorkerClient() {
            override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                val page = request.header("Referer") ?: request.header("Origin") ?: return null
                val blocked = filter.shouldBlock(FilterRequest(request.url.toString(), page, request.header("Accept")))
                return if (blocked) emptyResponse() else null
            }
        })
    }

    private fun WebResourceRequest.header(name: String): String? =
        requestHeaders?.entries?.find { it.key.equals(name, ignoreCase = true) }?.value

    private fun emptyResponse() = WebResourceResponse(
        "text/plain", "utf-8", 200, "OK", mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(ByteArray(0))
    )

    /** Shows a new window that the filter let through, unless another tab was opened meanwhile. */
    private fun showPopup(id: Long, arrived: Boolean) {
        val page = pages[id] ?: return
        val popup = page.popup ?: return
        if (arrived) page.popup = null
        if (popup.shown) return
        popup.shown = true
        if (_state.value.currentId == popup.openerId) select(id)
    }

    @SuppressLint("SetJavaScriptEnabled")
    // Look of pages

    fun setLook(new: PageLook) {
        look = new
        pages.values.forEach { applyLook(it.view) }
    }

    @SuppressLint("RequiresFeature")
    private fun applyLook(view: PageView) {
        view.settings.textZoom = view.normalTextZoom * look.textSize / 100
        if (canDarken) WebSettingsCompat.setAlgorithmicDarkeningAllowed(view.settings, look.dark)
    }

    /** Shows the current tab as on a computer, or as on a phone again. */
    fun setDesktop(on: Boolean) {
        val id = _state.value.currentId
        change(id) { it.copy(desktop = on) }
        val view = pages[id]?.view ?: return
        setDesktop(view, on)
        // Reloading would keep the old zoom
        val url = view.url
        if (url == null) view.reload() else view.loadUrl(url)
    }

    @SuppressLint("RequiresFeature")
    private fun setDesktop(view: PageView, on: Boolean) {
        val normal = WebSettings.getDefaultUserAgent(app)
        view.settings.userAgentString = if (on) desktopUserAgent(normal) else null
        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            // Newer sites read these fields instead of the text above
            val metadata = WebSettingsCompat.getUserAgentMetadata(view.settings)
            WebSettingsCompat.setUserAgentMetadata(
                view.settings,
                UserAgentMetadata.Builder(metadata).setMobile(!on).setPlatform(if (on) "Linux" else "Android").build()
            )
        }
        view.desktopScript?.remove()
        view.desktopScript = if (on && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(view, DESKTOP_WIDTH, setOf("*"))
        } else null
    }

    // Search in the page

    fun find(text: String) {
        if (text.isEmpty()) stopFind() else currentPage()?.view?.findAllAsync(text)
    }

    fun findNext(forward: Boolean) {
        currentPage()?.view?.findNext(forward)
    }

    fun stopFind() {
        pages.values.forEach { it.view.clearMatches() }
        _found.value = FindResult()
    }

    /** For Android's print screen, which can also save a PDF. */
    fun printAdapter(name: String): PrintDocumentAdapter? = currentPage()?.view?.createPrintDocumentAdapter(name)

    private fun createPage(id: Long): Page {
        val isPrivate = tab(id)?.isPrivate == true
        val view = PageView(context, isPrivate)
        // Has to come before anything else is done with the view
        @SuppressLint("RequiresFeature")
        if (isPrivate) WebViewCompat.setProfile(view, openPrivateProfile())
        val page = Page(view)
        page.lastUsed = ++clock
        pages[id] = page
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = false
            allowContentAccess = false
            // Lets links open new tabs. Pop-ups without a tap stay blocked.
            setSupportMultipleWindows(true)
        }
        applyLook(view)
        if (tab(id)?.desktop == true) setDesktop(view, true)
        view.setFindListener { current, count, done ->
            if (done && id == _state.value.currentId) _found.value = if (count == 0) FindResult() else FindResult(current + 1, count)
        }
        view.webViewClient = Client(id, page)
        view.webChromeClient = Chrome(id)
        view.setDownloadListener { url, userAgent, disposition, mimeType, size ->
            onDownload(id, url, userAgent, disposition, mimeType, size)
        }
        view.setOnLongClickListener { showLinkMenu(id, view) }
        change(id) { it.copy(generation = it.generation + 1) }
        return page
    }

    private fun showLinkMenu(id: Long, view: WebView): Boolean {
        val isLink = when (view.hitTestResult.type) {
            WebView.HitTestResult.SRC_ANCHOR_TYPE,
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE,
            WebView.HitTestResult.IMAGE_TYPE -> true
            else -> false
        }
        if (!isLink) return false
        val answer = Handler(Looper.getMainLooper()) { message ->
            val link = message.data.getString("url")?.takeIf(AddressInput::isWebUrl)
            val image = message.data.getString("src")?.takeIf(AddressInput::isWebUrl)
            if (link != null || image != null) ask(Prompt.LinkMenu(link, image, id))
            true
        }
        view.requestFocusNodeHref(answer.obtainMessage())
        return true
    }

    // Downloads and other apps

    private fun onDownload(
        id: Long, url: String, userAgent: String?, disposition: String?, mimeType: String?, size: Long
    ) {
        val tab = tab(id) ?: return
        pages[id]?.next = null
        // A new window can also show a file that the page before it made
        val makers = listOfNotNull(pages[id], tab.parentId?.let(pages::get)).map { it.files }
        closeIfEmpty(tab)
        if (!AddressInput.isWebUrl(url)) {
            scope.launch {
                val request = pageDownload(url, makers, mimeType, tab.url)
                if (request == null) listener.onDownloadUnsupported() else ask(Prompt.Download(request))
            }
            return
        }
        val name = URLUtilCompat.guessFileName(url, disposition, mimeType)
        ask(Prompt.Download(DownloadRequest(url, name, mimeType, size, userAgent, tab.url, cookiesFor(id, url), isPrivate = tab.isPrivate)))
    }

    /** For files without a server: blob: and data: addresses. */
    private suspend fun pageDownload(url: String, makers: List<PageFiles>, mimeType: String?, pageUrl: String): DownloadRequest? {
        val file = if (url.startsWith("blob:", ignoreCase = true)) {
            makers.firstNotNullOfOrNull { it.find(url) }
        } else {
            readDataUrl(url)?.let { (type, bytes) ->
                PageFile(makers.firstOrNull()?.nameOfData().orEmpty(), type, bytes.size.toLong()) { out, onProgress ->
                    out.write(bytes)
                    onProgress(bytes.size.toLong())
                }
            }
        } ?: return null
        val type = file.type.ifEmpty { mimeType.orEmpty() }
        val name = safeFileName(file.name, extensionOf(type))
        return DownloadRequest(url, name, type, file.size, null, pageUrl, null, file.content)
    }

    fun downloadImage(menu: Prompt.LinkMenu) {
        val url = menu.imageUrl ?: return
        val name = URLUtilCompat.guessFileName(url, null, null)
        dismissPrompt()
        val userAgent = pages[menu.tabId]?.view?.settings?.userAgentString
        val tab = tab(menu.tabId)
        ask(
            Prompt.Download(
                DownloadRequest(
                    url, name, null, -1, userAgent, tab?.url, cookiesFor(menu.tabId, url), isPrivate = tab?.isPrivate == true
                )
            )
        )
    }

    /** Closes a tab that a link opened only to start a download or another app. */
    private fun closeIfEmpty(tab: TabInfo) {
        val nothingLoaded = pages[tab.id]?.view?.copyBackForwardList()?.size == 0
        // WebView is still inside a callback of this page, so close it afterwards
        if (tab.parentId != null && nothingLoaded) Handler(Looper.getMainLooper()).post { close(tab.id) }
        else change(tab.id) { it.copy(loading = false) }
    }

    private fun openApp(id: Long, url: String) {
        val tab = tab(id) ?: return
        val currentId = _state.value.currentId
        if (id != currentId && pages[id]?.popup?.openerId != currentId) return
        val scheme = url.toUri().scheme?.lowercase()
        if (scheme == null || scheme in PRIVATE_SCHEMES) return
        val intent = try {
            Intent.parseUri(url, if (scheme == "intent") Intent.URI_INTENT_SCHEME else 0)
        } catch (_: URISyntaxException) {
            return
        }
        if (intent.data?.scheme?.lowercase() in PRIVATE_SCHEMES) return
        val fallback = intent.getStringExtra("browser_fallback_url")?.takeIf(AddressInput::isWebUrl)
        // The page may only reach screens that apps open to the web, and never a chosen one
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.component = null
        intent.selector = null
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        closeIfEmpty(tab)
        ask(Prompt.OpenApp(intent, fallback, id))
    }

    private inner class Client(private val id: Long, private val page: Page) : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url.toString()
            if (AddressInput.isWebUrl(url)) {
                // Ads often open a harmless address first, which then redirects
                if (request.isForMainFrame && isBlockedPopup(url)) return true
                if (request.isForMainFrame) page.mainUrl = url
                return false
            }
            // Files made by the page itself. They reach the download listener when they can't be shown.
            if (request.url.scheme == "about" || request.url.scheme == "blob") return false
            if (request.isForMainFrame || request.hasGesture()) openApp(id, url)
            return true
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (filter == null) return null
            val url = request.url.toString()
            if (request.isForMainFrame) {
                if (isBlockedPopup(url)) return emptyResponse()
                page.next = Load(url)
                return null
            }
            // The first requests of a new page can arrive before onPageStarted
            val load = page.next ?: page.shown
            if (!filter.shouldBlock(FilterRequest(url, load.url, request.header("Accept")))) return null
            load.blocked.incrementAndGet()
            load.toHide += url
            showCount()
            return emptyResponse()
        }

        /** Pages can have many requests stopped at once, so the number on screen follows a bit later. */
        private fun showCount() {
            if (!page.countPending.compareAndSet(false, true)) return
            Handler(Looper.getMainLooper()).postDelayed({
                page.countPending.set(false)
                if (pages[id] !== page) return@postDelayed
                change(id) { it.copy(blocked = page.shown.blocked.get()) }
                val urls = generateSequence { page.shown.toHide.poll() }.toSet()
                if (urls.isNotEmpty()) page.view.evaluateJavascript(PageScripts.hideBlocked(urls), null)
            }, COUNT_DELAY)
        }

        /** Called on network threads too. Closes the new window again when the filter doesn't want it. */
        private fun isBlockedPopup(url: String): Boolean {
            val popup = page.popup ?: return false
            if (filter?.shouldBlockPopup(PopupRequest(url, popup.pageUrl, popup.linkUrl)) != true) return false
            Handler(Looper.getMainLooper()).post {
                // Several requests of one window can end up here
                if (page.popup == null || pages[id] !== page) return@post
                page.popup = null
                close(id)
                pages[popup.openerId]?.shown?.let { shown ->
                    shown.blocked.incrementAndGet()
                    change(popup.openerId) { it.copy(blocked = shown.blocked.get()) }
                }
                tab(popup.openerId)?.let { listener.onPopupBlocked(url, it) }
            }
            return true
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            page.mainUrl = url
            page.shown = (page.next ?: Load(url)).also { it.url = url }
            page.next = null
            change(id) { it.copy(url = url, loading = true, blocked = page.shown.blocked.get()) }
            updateNavigation(id)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            page.shown.url = url
            hideAds(page)
            if (page.popup != null && AddressInput.isWebUrl(url)) showPopup(id, arrived = true)
            change(id) { it.copy(url = url, committed = true) }
            updateNavigation(id)
            val tab = tab(id) ?: return
            if (isReload || !AddressInput.isWebUrl(url) || tab.error != null || tab.isPrivate) return
            // WebView answers with the address while there is no title
            listener.onVisited(url, view.title.orEmpty().takeUnless { it in url }.orEmpty())
        }

        override fun onPageCommitVisible(view: WebView, url: String) = hideAds(page)

        override fun onPageFinished(view: WebView, url: String) {
            hideAds(page)
            // Left over when a page was stopped before it answered
            page.next = null
            change(id) { it.copy(loading = false) }
            updateNavigation(id)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) {
                showPopup(id, arrived = true)
                fail(PageError(PageError.Kind.CONNECTION, request.url.toString(), error.description.toString()))
            }
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            if (error.url.trimEnd('/') == page.mainUrl.trimEnd('/')) {
                fail(PageError(PageError.Kind.CERTIFICATE, error.url))
            }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            val url = tab(id)?.url.orEmpty()
            if (id == _state.value.currentId) exitFullscreen()
            destroyPage(id)
            // A paused tab just loads again when it is opened
            if (id == _state.value.currentId) fail(PageError(PageError.Kind.CRASHED, url))
            return true
        }

        private fun fail(error: PageError) = change(id) { it.copy(error = error, loading = false) }
    }

    private inner class Chrome(private val id: Long) : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            change(id) { it.copy(progress = newProgress) }
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            val tab = tab(id) ?: return
            if (title.isNullOrBlank() || tab.error != null) return
            change(id) { it.copy(title = title) }
            if (!tab.isPrivate) view.url?.let { listener.onTitle(it, title) }
        }

        override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
            val tab = tab(id) ?: return
            if (icon == null || tab.isPrivate || tab.error != null) return
            view.url?.let { listener.onIcon(it, icon) }
        }

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, result: Message): Boolean {
            if (!isUserGesture || id != _state.value.currentId) return false
            val link = view.hitTestResult.takeIf { it.type == WebView.HitTestResult.SRC_ANCHOR_TYPE }?.extra
            val tab = addTab(parentId = id)
            change(tab.id) { it.copy(isStartPage = false, loading = true) }
            val page = createPage(tab.id)
            page.popup = Popup(id, tab(id)?.url.orEmpty(), link)
            (result.obj as WebView.WebViewTransport).webView = page.view
            result.sendToTarget()
            // Shown when its page arrives. Pages can also fill a window themselves, without an address.
            Handler(Looper.getMainLooper()).postDelayed({ showPopup(tab.id, arrived = false) }, POPUP_DELAY)
            return true
        }

        override fun onCloseWindow(window: WebView) {
            Handler(Looper.getMainLooper()).post { close(id) }
        }

        override fun onShowFileChooser(
            webView: WebView, filePathCallback: ValueCallback<Array<Uri>>, fileChooserParams: FileChooserParams
        ): Boolean = ask(Prompt.ChooseFiles(fileChooserParams) { filePathCallback.onReceiveValue(it) })

        override fun onPermissionRequest(request: PermissionRequest) {
            val wants = request.resources.mapNotNull {
                when (it) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> SitePermission.CAMERA
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> SitePermission.MICROPHONE
                    else -> null
                }
            }.toSet()
            // Anything else, such as keys for protected videos, stays refused
            if (wants.isEmpty() || wants.size != request.resources.size) {
                request.deny()
                return
            }
            askPermission(id, request.origin.toString(), wants, request) { allow ->
                if (allow) request.grant(request.resources) else request.deny()
            }
        }

        override fun onPermissionRequestCanceled(request: PermissionRequest) = dropPermission { it.source === request }

        override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) =
            // Cactus remembers the choices itself, so WebView doesn't have to
            askPermission(id, origin, setOf(SitePermission.LOCATION), null) { callback.invoke(origin, it, false) }

        override fun onGeolocationPermissionsHidePrompt() =
            dropPermission { it.tabId == id && SitePermission.LOCATION in it.wants }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (_fullscreen.value != null || id != _state.value.currentId) {
                callback.onCustomViewHidden()
                return
            }
            _fullscreen.value = FullscreenView(view, callback)
        }

        override fun onHideCustomView() {
            _fullscreen.value = null
        }
    }

    private companion object {
        const val MAX_PAUSED = 2
        const val PRIVATE_PROFILE = "private-"
        const val COUNT_DELAY = 250L
        const val POPUP_DELAY = 1_200L
        val PRIVATE_SCHEMES = setOf("file", "content", "javascript", "data", "blob", "about")
    }
}
