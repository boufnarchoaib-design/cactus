package com.boufnar.cactus

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.webkit.WebSettings
import androidx.annotation.StringRes
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.boufnar.cactus.adblock.AdBlocker
import com.boufnar.cactus.data.Appearance
import com.boufnar.cactus.data.BlockingSettings
import com.boufnar.cactus.data.Bookmark
import com.boufnar.cactus.data.GroupRow
import com.boufnar.cactus.data.HistoryEntry
import com.boufnar.cactus.data.SearchEngine
import com.boufnar.cactus.data.Shortcut
import com.boufnar.cactus.data.SiteChoice
import com.boufnar.cactus.data.Suggestion
import com.boufnar.cactus.data.TabRow
import com.boufnar.cactus.data.Wallpaper
import com.boufnar.cactus.data.likePattern
import com.boufnar.cactus.engine.AddressInput
import com.boufnar.cactus.engine.BrowserEngine
import com.boufnar.cactus.engine.BrowserState
import com.boufnar.cactus.engine.DownloadItem
import com.boufnar.cactus.engine.DownloadRequest
import com.boufnar.cactus.engine.EngineListener
import com.boufnar.cactus.engine.FilterRequest
import com.boufnar.cactus.engine.PageLook
import com.boufnar.cactus.engine.PopupRequest
import com.boufnar.cactus.engine.RequestFilter
import com.boufnar.cactus.engine.PageContent
import com.boufnar.cactus.engine.SavedTab
import com.boufnar.cactus.engine.SitePermission
import com.boufnar.cactus.engine.TabGroup
import com.boufnar.cactus.engine.TabInfo
import com.boufnar.cactus.update.Release
import com.boufnar.cactus.update.UpdateState
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A short text shown at the bottom of the screen. It can have a [button]. */
class UserMessage(
    @param:StringRes val text: Int,
    val argument: String? = null,
    @param:StringRes val button: Int? = null,
    val onButton: () -> Unit = {}
)

/** All downloads that run now, as one. [part] goes from 0 to 1, and is null when no size is known. */
data class DownloadProgress(val status: DownloadItem.Status, val part: Float?)

/** How the page at [url] looked when its tab was left. */
class TabPreview(val url: String, val image: ImageBitmap)

class BrowserViewModel(application: Application) : AndroidViewModel(application), EngineListener {
    private val app = application as CactusApp
    private val history = app.database.history()
    private val bookmarkDao = app.database.bookmarks()
    private val tabDao = app.database.tabs()
    private val restored = CompletableDeferred<Unit>()
    private val messageQueue = Channel<UserMessage>(Channel.BUFFERED)

    val engine = BrowserEngine(
        app,
        filter = object : RequestFilter {
            override fun shouldBlock(request: FilterRequest) =
                app.adBlocker.shouldBlock(request.url, request.pageUrl, request.accept)

            override fun shouldBlockPopup(request: PopupRequest) =
                app.adBlocker.shouldBlockPopup(request.url, request.pageUrl, request.linkUrl)

            override fun hidingStyle(pageUrl: String) = app.adBlocker.hidingStyle(pageUrl)
        },
        listener = this
    )
    val messages = messageQueue.receiveAsFlow()

    val bookmarks: StateFlow<List<Bookmark>> =
        bookmarkDao.all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val searchEngine: StateFlow<SearchEngine> =
        app.settings.searchEngine.stateIn(viewModelScope, SharingStarted.Eagerly, SearchEngine.DUCKDUCKGO)
    val glass: StateFlow<Boolean> = app.settings.glass.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val blocking: StateFlow<BlockingSettings> =
        app.settings.blocking.stateIn(viewModelScope, SharingStarted.Eagerly, BlockingSettings())
    val textSize: StateFlow<Int> = app.settings.textSize.stateIn(viewModelScope, SharingStarted.Eagerly, 100)
    val darkPages: StateFlow<Boolean> = app.settings.darkPages.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val lockPrivate: StateFlow<Boolean> = app.settings.lockPrivate.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private val _privateLocked = MutableStateFlow(false)
    /** True after Cactus was left with private tabs open, until the user unlocks them. */
    val privateLocked: StateFlow<Boolean> = _privateLocked.asStateFlow()
    /** When the filter lists were made, or 0 while they load. */
    val filterDate: StateFlow<Long> = app.adBlocker.listDate
    private val _updatingFilters = MutableStateFlow(false)
    val updatingFilters: StateFlow<Boolean> = _updatingFilters.asStateFlow()

    init {
        viewModelScope.launch {
            val rows = tabDao.all()
            val groups = tabDao.groups()
            engine.restore(
                rows.map { SavedTab(it.id, it.url, it.title, it.parentId, it.groupId) },
                rows.find { it.selected }?.id,
                groups.map { TabGroup(it.id, it.name, it.color) }
            )
            restored.complete(Unit)
            saveTabsOnChange()
        }
        viewModelScope.launch { app.settings.shortcuts.distinctUntilChanged().collect(::findShortcutIcons) }
        viewModelScope.launch { filterDate.collect { if (it > 0) engine.hideAds() } }
        viewModelScope.launch { combine(app.settings.textSize, app.settings.darkPages, ::PageLook).collect(engine::setLook) }
        viewModelScope.launch {
            // Without private tabs there is nothing to lock
            engine.state.collect { state -> if (state.tabs.none { it.isPrivate }) _privateLocked.value = false }
        }
    }

    /** Small pictures of the open tabs, by tab. They are never saved. */
    val previews = mutableStateMapOf<Long, TabPreview>()

    fun setPreview(tab: TabInfo, image: ImageBitmap) {
        val open = engine.state.value.tabs.map { it.id }
        previews.keys.retainAll { it in open }
        if (tab.id in open) previews[tab.id] = TabPreview(tab.url, image)
    }

    // Tabs

    @OptIn(FlowPreview::class)
    private suspend fun saveTabsOnChange() {
        engine.state.map(::rowsOf).distinctUntilChanged().debounce(500).collect { (tabs, groups) -> tabDao.replaceAll(tabs, groups) }
    }

    /** What to save. Private tabs and their groups are left out. */
    private fun rowsOf(state: BrowserState): Pair<List<TabRow>, List<GroupRow>> {
        val tabs = state.tabs.filterNot { it.isPrivate }.mapIndexed { index, tab ->
            TabRow(tab.id, tab.url, tab.title, tab.parentId, index, selected = tab.id == state.currentId, tab.groupId)
        }
        val groups = state.groups.filter { group -> tabs.any { it.groupId == group.id } }
        return tabs to groups.map { GroupRow(it.id, it.name, it.color) }
    }

    fun setTextSize(percent: Int) {
        app.scope.launch { app.settings.setTextSize(percent) }
    }

    fun setDarkPages(on: Boolean) {
        app.scope.launch { app.settings.setDarkPages(on) }
    }

    fun setLockPrivate(on: Boolean) {
        app.scope.launch { app.settings.setLockPrivate(on) }
    }

    fun unlockPrivate() {
        _privateLocked.value = false
    }

    /** Goes to the normal tab that was opened last, or to a new one. */
    fun showNormalTab() {
        val tab = engine.state.value.tabs.lastOrNull { !it.isPrivate }
        if (tab != null) engine.select(tab.id) else engine.newTab(isPrivate = false)
    }

    /** Shortcuts would show only a letter until their site is visited. */
    private fun findShortcutIcons(shortcuts: List<Shortcut>) {
        if (shortcuts.isNotEmpty()) icons.findMissing(shortcuts.map { it.url }, WebSettings.getDefaultUserAgent(app))
    }

    fun onStart() {
        engine.onStart()
        findShortcutIcons(shortcuts.value)
        app.adBlocker.updateIfOld()
        viewModelScope.launch { checkForUpdateDaily() }
    }

    fun onStop(rotating: Boolean) {
        engine.onStop()
        if (!rotating && lockPrivate.value && engine.state.value.tabs.any { it.isPrivate }) {
            engine.exitFullscreen()
            _privateLocked.value = true
        }
        if (!restored.isCompleted) return
        val (tabs, groups) = rowsOf(engine.state.value)
        app.scope.launch { tabDao.replaceAll(tabs, groups) }
    }

    private val outsideTabs = mutableSetOf<Long>()
    private val outsideLinks = Channel<Unit>(Channel.CONFLATED)
    /** Tells when a link from another app was opened, so its page has to come to the front. */
    val linksOpened = outsideLinks.receiveAsFlow()

    /** Tabs with a link from another app. Back returns to that app instead of the home page. */
    fun isFromOutside(tabId: Long) = tabId in outsideTabs

    /** A link from another app. */
    fun openFromOutside(url: String) {
        if (!AddressInput.isWebUrl(url)) return
        viewModelScope.launch {
            restored.await()
            openInNewTab(url)
            outsideTabs += engine.state.value.currentId
            outsideLinks.trySend(Unit)
        }
    }

    /** Uses the current tab when it is still empty. */
    fun openInNewTab(url: String) {
        val current = engine.state.value.current
        if (current?.isStartPage == true && !current.isPrivate) engine.load(url) else engine.newTab(url)
    }

    /** Closes a tab, and offers to open its page again unless it was private. */
    fun closeTab(id: Long) {
        val state = engine.state.value
        val tab = state.tabs.find { it.id == id } ?: return
        val group = state.groups.find { it.id == tab.groupId }
        engine.close(id)
        if (tab.isPrivate) tellPrivateEnd()
        if (tab.isStartPage || tab.isPrivate) return
        messageQueue.trySend(UserMessage(R.string.tab_closed, button = R.string.undo) {
            engine.newTab(tab.url, inBackground = id != state.currentId, isPrivate = false, group = group)
        })
    }

    fun closeAll(isPrivate: Boolean) {
        engine.closeAll(isPrivate)
        if (isPrivate) tellPrivateEnd()
    }

    /** Closes a group with its tabs, and offers to open them again unless they were private. */
    fun closeGroup(group: TabGroup) {
        val tabs = engine.state.value.tabs.filter { it.groupId == group.id }
        engine.close(tabs.map { it.id }.toSet())
        if (tabs.any { it.isPrivate }) {
            tellPrivateEnd()
            return
        }
        messageQueue.trySend(UserMessage(R.string.group_closed, button = R.string.undo) {
            for (tab in tabs) engine.newTab(tab.url.ifEmpty { null }, inBackground = true, isPrivate = false, group = group)
        })
    }

    private fun tellPrivateEnd() {
        if (engine.state.value.tabs.none { it.isPrivate }) showMessage(R.string.private_data_deleted)
    }

    fun openTyped(text: String) {
        AddressInput.toUrl(text, searchEngine.value.prefix)?.let(engine::load)
    }

    /** Without [text], these are the bookmarks and the pages visited most. */
    suspend fun suggestions(text: String): List<Suggestion> = history.suggest(likePattern(text.trim()), 8)

    val searchSuggestionsOn: StateFlow<Boolean> =
        app.settings.searchSuggestions.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setSearchSuggestions(on: Boolean) {
        app.scope.launch { app.settings.setSearchSuggestions(on) }
    }

    /** Searches that the search engine suggests for [text]. Private tabs tell it nothing. */
    suspend fun searchSuggestions(text: String): List<String> {
        val isPrivate = engine.state.value.current?.isPrivate != false
        // Read from the store, because the flow above starts with a guess
        if (isPrivate || !app.settings.searchSuggestions.first()) return emptyList()
        return SearchSuggestions.of(app.settings.searchEngine.first(), text)
    }

    // History and bookmarks

    override fun onVisited(url: String, title: String) {
        app.scope.launch { history.visit(url, title, System.currentTimeMillis()) }
    }

    override fun onTitle(url: String, title: String) {
        app.scope.launch { history.setTitle(url, title) }
    }

    // Needed before the properties down here are set
    val icons: SiteIcons get() = app.icons

    override fun onIcon(url: String, icon: Bitmap) = icons.add(url, icon)

    fun history(search: String): Flow<List<HistoryEntry>> = history.search(likePattern(search), 500)

    fun deleteHistory(url: String) {
        app.scope.launch { history.delete(url) }
    }

    fun toggleBookmark(tab: TabInfo) {
        app.scope.launch {
            if (bookmarkDao.all().first().any { it.url == tab.url }) {
                bookmarkDao.delete(tab.url)
                showMessage(R.string.bookmark_removed)
            } else {
                bookmarkDao.add(Bookmark(tab.url, tab.title, System.currentTimeMillis()))
                showMessage(R.string.bookmark_added)
            }
        }
    }

    fun deleteBookmark(url: String) {
        val old = bookmarks.value.find { it.url == url } ?: return
        app.scope.launch { bookmarkDao.delete(url) }
        messageQueue.trySend(UserMessage(R.string.bookmark_removed, button = R.string.undo) {
            app.scope.launch { bookmarkDao.add(old) }
        })
    }

    /** Adds the bookmarks of a file that another browser made. */
    fun importBookmarks(file: Uri) {
        app.scope.launch {
            val found = try {
                withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(file)?.use { BookmarkFile.read(it, System.currentTimeMillis()) }
                }
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
            if (found == null) {
                showMessage(R.string.import_failed)
                return@launch
            }
            val answers = bookmarkDao.addMissing(found)
            val added = found.filterIndexed { index, _ -> answers[index] != -1L }
            if (added.isEmpty()) {
                showMessage(R.string.import_nothing)
                return@launch
            }
            messageQueue.trySend(UserMessage(R.string.import_done, added.size.toString(), R.string.undo) {
                app.scope.launch { bookmarkDao.delete(added) }
            })
        }
    }

    fun exportBookmarks(file: Uri) {
        app.scope.launch {
            val text = BookmarkFile.write(bookmarkDao.all().first())
            val done = try {
                withContext(Dispatchers.IO) {
                    // Otherwise the end of an older, longer file would stay
                    app.contentResolver.openOutputStream(file, "wt")?.use { it.write(text.toByteArray()) } != null
                }
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                false
            }
            showMessage(if (done) R.string.export_done else R.string.export_failed)
        }
    }

    // Home

    val shortcuts: StateFlow<List<Shortcut>> =
        app.settings.shortcuts.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val wallpaper: StateFlow<Wallpaper> =
        app.settings.wallpaper.stateIn(viewModelScope, SharingStarted.Eagerly, Wallpaper.DUNES)

    fun setWallpaper(wallpaper: Wallpaper) {
        app.scope.launch { app.settings.setWallpaper(wallpaper) }
    }

    /** Puts [new] in the place of [old], or at the end. */
    fun saveShortcut(old: Shortcut?, new: Shortcut) {
        app.scope.launch {
            app.settings.changeShortcuts { all -> if (old in all) all.map { if (it == old) new else it } else all + new }
        }
    }

    fun addShortcut(tab: TabInfo) {
        saveShortcut(null, Shortcut(tab.title, tab.url))
        showMessage(R.string.shortcut_added)
    }

    fun removeShortcut(shortcut: Shortcut) {
        val index = shortcuts.value.indexOf(shortcut)
        app.scope.launch { app.settings.changeShortcuts { it - shortcut } }
        messageQueue.trySend(UserMessage(R.string.shortcut_removed, button = R.string.undo) {
            app.scope.launch {
                app.settings.changeShortcuts { it.toMutableList().apply { add(index.coerceIn(0, size), shortcut) } }
            }
        })
    }

    // Downloads

    /** Downloads that were started, until the screen has shown how they ended. */
    private val watched = MutableStateFlow<Set<Long>>(emptySet())
    /** How much of the files that pages made is saved, from 0 to 1. */
    private val saving = MutableStateFlow<Map<DownloadRequest, Float>>(emptyMap())

    fun startDownload(request: DownloadRequest) {
        val content = request.content
        app.scope.launch {
            val id = if (content == null) app.downloads.start(request) else savePageFile(request, content)
            if (id != null) watched.update { it + id }
            else showMessage(if (content == null) R.string.download_refused else R.string.page_file_failed)
            saving.update { it - request }
        }
    }

    private suspend fun savePageFile(request: DownloadRequest, content: PageContent): Long? {
        saving.update { it + (request to 0f) }
        return app.downloads.save(request, content) { done ->
            saving.update { it + (request to if (request.size > 0) done.toFloat() / request.size else 1f) }
        }
    }

    /** Null when nothing is downloading. The download manager doesn't announce progress, so this asks for it. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val downloadProgress: Flow<DownloadProgress?> = combine(watched, saving, ::Pair).transformLatest { (ids, files) ->
        if (ids.isEmpty()) {
            emit(if (files.isEmpty()) null else DownloadProgress(DownloadItem.Status.RUNNING, files.values.average().toFloat()))
            return@transformLatest
        }
        // Small files would be done before the animation has started
        if (files.isEmpty()) {
            emit(DownloadProgress(DownloadItem.Status.RUNNING, null))
            delay(900)
        }
        while (true) {
            val list = downloads()
            // Read after the list, because that can give a download a new number
            val now = ids.map(app.downloads::currentId)
            val items = list.filter { it.id in now }
            val open = items.filter { it.status == DownloadItem.Status.RUNNING || it.status == DownloadItem.Status.WAITING }
            if (open.isEmpty() && files.isEmpty()) {
                if (items.isNotEmpty()) {
                    val failed = items.any { it.status == DownloadItem.Status.FAILED }
                    emit(DownloadProgress(if (failed) DownloadItem.Status.FAILED else DownloadItem.Status.DONE, 1f))
                    delay(2_800)
                }
                watched.update { it - ids }
                return@transformLatest
            }
            val parts = files.values + open.filter { it.total > 0 }.map { it.received.toFloat() / it.total }
            val stopped = files.isEmpty() && open.all { it.pause != null }
            emit(
                DownloadProgress(
                    if (stopped) DownloadItem.Status.WAITING else DownloadItem.Status.RUNNING,
                    if (parts.isEmpty()) null else parts.average().toFloat()
                )
            )
            delay(400)
        }
    }

    /** The list of downloads shows everything itself. */
    fun stopWatchingDownloads() {
        watched.value = emptySet()
    }

    suspend fun downloads(): List<DownloadItem> = app.downloads.list()

    fun openDownload(item: DownloadItem, from: Context) {
        if (!app.downloads.open(item, from)) showMessage(R.string.no_app_for_file)
    }

    suspend fun retryDownload(id: Long) {
        if (!app.downloads.retry(id)) showMessage(R.string.download_refused)
    }

    suspend fun deleteDownload(id: Long) = app.downloads.delete(id)

    override fun onDownloadUnsupported() = showMessage(R.string.download_unsupported)

    override fun onPopupBlocked(url: String, opener: TabInfo) {
        messageQueue.trySend(UserMessage(R.string.popup_blocked, AdBlocker.siteOf(url), R.string.open) {
            engine.newTab(url, parentId = opener.id, isPrivate = opener.isPrivate)
        })
    }

    // Permissions of sites

    /** Null until the setting was read. */
    val siteChoices: StateFlow<List<SiteChoice>?> =
        app.settings.siteChoices.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun saveSiteChoice(site: String, permissions: Set<SitePermission>, allowed: Boolean) {
        val new = permissions.map { SiteChoice(site, it.name, allowed) }
        app.scope.launch {
            app.settings.changeSiteChoices { old -> old.filterNot { o -> new.any { it.site == o.site && it.permission == o.permission } } + new }
        }
    }

    fun forgetSiteChoice(choice: SiteChoice) {
        app.scope.launch { app.settings.changeSiteChoices { it - choice } }
    }

    /** The user allowed the site, but Android doesn't allow Cactus. */
    fun tellPhoneRefused() {
        messageQueue.trySend(UserMessage(R.string.phone_refused, button = R.string.settings) {
            app.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${app.packageName}".toUri())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        })
    }

    // Ad blocking

    fun setBlocking(enabled: Boolean) {
        app.scope.launch { app.settings.setBlocking(enabled) }
    }

    /** Switches blocking on or off for the site of [url], and loads the page again to show it. */
    fun setBlockingOnSite(url: String, enabled: Boolean) {
        val site = AdBlocker.siteOf(url)
        if (site.isEmpty()) return
        viewModelScope.launch {
            // Blocking may be off because of a saved parent domain, which has to go too
            app.settings.setAllowedSites { sites ->
                if (enabled) sites.filterNot { AdBlocker.isAllowed(url, setOf(it)) }.toSet() else sites + site
            }
            val saved = app.settings.blocking.first()
            app.adBlocker.apply(AdBlocker.Settings(saved.enabled, saved.allowedSites))
            engine.reload()
        }
    }

    fun forgetAllowedSite(site: String) {
        app.scope.launch { app.settings.setAllowedSites { it - site } }
    }

    fun updateFilters() {
        if (_updatingFilters.value) return
        _updatingFilters.value = true
        viewModelScope.launch {
            val done = app.adBlocker.update()
            _updatingFilters.value = false
            showMessage(if (done) R.string.filters_updated else R.string.filters_failed)
        }
    }

    // Updates of the app

    val update: StateFlow<UpdateState> = app.updater.state
    val canUpdate: Boolean = app.updater.supported

    private suspend fun checkForUpdateDaily() {
        val now = System.currentTimeMillis()
        if (!canUpdate || now - app.settings.lastUpdateCheck.first() in 0 until DAY) return
        app.updater.check()
        // Without a connection, the next start tries again
        if (update.value !is UpdateState.Failed) app.settings.setLastUpdateCheck(now)
        val release = (update.value as? UpdateState.Available)?.release ?: return
        messageQueue.trySend(UserMessage(R.string.update_available, release.version, R.string.show) { showUpdate.trySend(Unit) })
    }

    /** Asks the screen to open the settings, where the update is. */
    val showUpdate = Channel<Unit>(Channel.CONFLATED)

    fun checkForUpdate() {
        app.scope.launch { app.updater.check() }
    }

    fun installUpdate(release: Release) {
        app.scope.launch { app.updater.install(release) }
    }

    // Settings

    fun setSearchEngine(engine: SearchEngine) {
        app.scope.launch { app.settings.setSearchEngine(engine) }
    }

    /** Null until the setting was read. */
    val appearance: StateFlow<Appearance?> = app.settings.appearance.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    /** Null for the green of Cactus. */
    val accent: StateFlow<Int?> = app.settings.accent.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setAppearance(appearance: Appearance) {
        app.scope.launch { app.settings.setAppearance(appearance) }
    }

    fun setAccent(color: Int?) {
        app.scope.launch { app.settings.setAccent(color) }
    }

    /** Null until the setting was read. */
    val welcomed: StateFlow<Boolean?> = app.settings.welcomed.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun closeWelcome() {
        app.scope.launch { app.settings.setWelcomed() }
    }

    fun setGlass(on: Boolean) {
        app.scope.launch { app.settings.setGlass(on) }
    }

    fun clearBrowsingData() {
        app.scope.launch { app.downloads.forgetRequests() }
        previews.clear()
        icons.clear()
        engine.clearSiteData {
            app.scope.launch {
                history.clear()
                showMessage(R.string.data_cleared)
            }
        }
    }

    fun showMessage(@StringRes text: Int, argument: String? = null) {
        messageQueue.trySend(UserMessage(text, argument))
    }

    override fun onCleared() = engine.destroy()

    private companion object {
        const val DAY = 24 * 3_600_000L
    }
}
