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

/** [prefix] is followed by the encoded search text, and so is [suggestions]. */
enum class SearchEngine(val label: String, val prefix: String, val suggestions: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=", "https://duckduckgo.com/ac/?type=list&q="),
    GOOGLE(
        "Google", "https://www.google.com/search?q=",
        "https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8&q="
    ),
    BING("Bing", "https://www.bing.com/search?q=", "https://www.bing.com/osjson.aspx?query="),
    BRAVE("Brave Search", "https://search.brave.com/search?q=", "https://search.brave.com/api/suggest?q="),
    ECOSIA("Ecosia", "https://www.ecosia.org/search?q=", "https://ac.ecosia.org/autocomplete?type=list&q=")
}

/** [allowedSites] are the sites where nothing is blocked. */
data class BlockingSettings(val enabled: Boolean = true, val allowedSites: Set<String> = emptySet())

class SettingsStore(private val context: Context) {
    private val searchEngineKey = stringPreferencesKey("search_engine")
    private val searchSuggestionsKey = booleanPreferencesKey("search_suggestions")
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
    private val appearanceKey = stringPreferencesKey("appearance")
    private val accentKey = intPreferencesKey("accent")
    private val siteChoicesKey = stringSetPreferencesKey("site_choices")

    val searchEngine: Flow<SearchEngine> = context.settings.data.map { saved ->
        SearchEngine.entries.find { it.name == saved[searchEngineKey] } ?: SearchEngine.DUCKDUCKGO
    }

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.settings.edit { it[searchEngineKey] = engine.name }
    }

    /** Whether the search engine gets the text while it is typed, to suggest searches. */
    val searchSuggestions: Flow<Boolean> = context.settings.data.map { it[searchSuggestionsKey] ?: true }

    suspend fun setSearchSuggestions(on: Boolean) {
        context.settings.edit { it[searchSuggestionsKey] = on }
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

    val appearance: Flow<Appearance> = context.settings.data.map { saved ->
        Appearance.entries.find { it.name == saved[appearanceKey] } ?: Appearance.SYSTEM
    }

    suspend fun setAppearance(appearance: Appearance) {
        context.settings.edit { it[appearanceKey] = appearance.name }
    }

    /** The color of the app, or null for its own green. */
    val accent: Flow<Int?> = context.settings.data.map { it[accentKey] }

    suspend fun setAccent(color: Int?) {
        context.settings.edit { if (color == null) it.remove(accentKey) else it[accentKey] = color }
    }

    /** Which sites may use the camera, the microphone or the location. */
    val siteChoices: Flow<List<SiteChoice>> = context.settings.data.map { saved ->
        saved[siteChoicesKey].orEmpty().mapNotNull(SiteChoice::fromText)
    }

    suspend fun changeSiteChoices(change: (List<SiteChoice>) -> List<SiteChoice>) {
        context.settings.edit { saved ->
            val old = saved[siteChoicesKey].orEmpty().mapNotNull(SiteChoice::fromText)
            saved[siteChoicesKey] = change(old).map { it.toText() }.toSet()
        }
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
