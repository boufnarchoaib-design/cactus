package com.boufnar.cactus.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settings by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

/** [prefix] is followed by the encoded search text. */
enum class SearchEngine(val label: String, val prefix: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    GOOGLE("Google", "https://www.google.com/search?q="),
    BING("Bing", "https://www.bing.com/search?q="),
    BRAVE("Brave Search", "https://search.brave.com/search?q="),
    ECOSIA("Ecosia", "https://www.ecosia.org/search?q=")
}

/** [allowedSites] are the sites where nothing is blocked. */
data class BlockingSettings(val enabled: Boolean = true, val allowedSites: Set<String> = emptySet())

class SettingsStore(private val context: Context) {
    private val searchEngineKey = stringPreferencesKey("search_engine")
    private val glassKey = booleanPreferencesKey("glass")
    private val welcomedKey = booleanPreferencesKey("welcomed")
    private val updateCheckKey = longPreferencesKey("update_check")
    private val shortcutsKey = stringPreferencesKey("shortcuts")
    private val wallpaperKey = stringPreferencesKey("wallpaper")
    private val textSizeKey = intPreferencesKey("text_size")
    private val darkPagesKey = booleanPreferencesKey("dark_pages")
    private val lockPrivateKey = booleanPreferencesKey("lock_private")
    private val blockingKey = booleanPreferencesKey("blocking")
    private val allowedSitesKey = stringSetPreferencesKey("allowed_sites")

    val searchEngine: Flow<SearchEngine> = context.settings.data.map { saved ->
        SearchEngine.entries.find { it.name == saved[searchEngineKey] } ?: SearchEngine.DUCKDUCKGO
    }

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.settings.edit { it[searchEngineKey] = engine.name }
    }

    val glass: Flow<Boolean> = context.settings.data.map { it[glassKey] ?: true }

    suspend fun setGlass(on: Boolean) {
        context.settings.edit { it[glassKey] = on }
    }

    val shortcuts: Flow<List<Shortcut>> = context.settings.data.map { saved ->
        saved[shortcutsKey]?.let(Shortcut::fromText) ?: Shortcut.DEFAULTS
    }

    suspend fun changeShortcuts(change: (List<Shortcut>) -> List<Shortcut>) {
        context.settings.edit { saved ->
            val old = saved[shortcutsKey]?.let(Shortcut::fromText) ?: Shortcut.DEFAULTS
            saved[shortcutsKey] = Shortcut.toText(change(old).distinctBy { it.url })
        }
    }

    val wallpaper: Flow<Wallpaper> = context.settings.data.map { saved ->
        Wallpaper.entries.find { it.name == saved[wallpaperKey] } ?: Wallpaper.DUNES
    }

    suspend fun setWallpaper(wallpaper: Wallpaper) {
        context.settings.edit { it[wallpaperKey] = wallpaper.name }
    }

    /** Size of the text on pages, in percent. */
    val textSize: Flow<Int> = context.settings.data.map { it[textSizeKey] ?: 100 }

    suspend fun setTextSize(percent: Int) {
        context.settings.edit { it[textSizeKey] = percent }
    }

    val darkPages: Flow<Boolean> = context.settings.data.map { it[darkPagesKey] ?: false }

    suspend fun setDarkPages(on: Boolean) {
        context.settings.edit { it[darkPagesKey] = on }
    }

    /** Whether private tabs ask for the screen lock after Cactus was left. */
    val lockPrivate: Flow<Boolean> = context.settings.data.map { it[lockPrivateKey] ?: false }

    suspend fun setLockPrivate(on: Boolean) {
        context.settings.edit { it[lockPrivateKey] = on }
    }

    /** When Cactus last looked for a new version of itself, or 0. */
    val lastUpdateCheck: Flow<Long> = context.settings.data.map { it[updateCheckKey] ?: 0 }

    suspend fun setLastUpdateCheck(time: Long) {
        context.settings.edit { it[updateCheckKey] = time }
    }

    /** True once the introduction was closed. */
    val welcomed: Flow<Boolean> = context.settings.data.map { it[welcomedKey] ?: false }

    suspend fun setWelcomed() {
        context.settings.edit { it[welcomedKey] = true }
    }

    val blocking: Flow<BlockingSettings> = context.settings.data.map { saved ->
        BlockingSettings(saved[blockingKey] ?: true, saved[allowedSitesKey].orEmpty())
    }

    suspend fun setBlocking(enabled: Boolean) {
        context.settings.edit { it[blockingKey] = enabled }
    }

    suspend fun setAllowedSites(change: (Set<String>) -> Set<String>) {
        context.settings.edit { it[allowedSitesKey] = change(it[allowedSitesKey].orEmpty()) }
    }
}
