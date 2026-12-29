package com.boufnar.cactus.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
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

class SettingsStore(private val context: Context) {
    private val searchEngineKey = stringPreferencesKey("search_engine")

    val searchEngine: Flow<SearchEngine> = context.settings.data.map { saved ->
        SearchEngine.entries.find { it.name == saved[searchEngineKey] } ?: SearchEngine.DUCKDUCKGO
    }

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.settings.edit { it[searchEngineKey] = engine.name }
    }
}
