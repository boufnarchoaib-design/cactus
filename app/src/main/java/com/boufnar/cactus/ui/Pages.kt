package com.boufnar.cactus.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.R
import com.boufnar.cactus.TabPreview
import com.boufnar.cactus.data.Bookmark
import com.boufnar.cactus.data.HistoryEntry
import com.boufnar.cactus.engine.PageError
import com.boufnar.cactus.engine.TabInfo

private enum class HomePart(@param:StringRes val text: Int) {
    ALL(R.string.all), TABS(R.string.tabs), BOOKMARKS(R.string.bookmarks), RECENT(R.string.recent)
}

/** Shown in a new tab: [hero] fills the first screen. Below it are the other tabs, bookmarks and the last visited pages. */
@Composable
fun StartPage(
    tabs: List<TabInfo>,
    previews: Map<Long, TabPreview>,
    bookmarks: List<Bookmark>,
    history: List<HistoryEntry>,
    onSearch: () -> Unit,
    onSelectTab: (Long) -> Unit,
    onCloseTab: (Long) -> Unit,
    onOpen: (String) -> Unit,
    isPrivate: Boolean,
    onDownloads: () -> Unit,
    list: LazyListState,
    hero: @Composable () -> Unit
) {
    var part by rememberSaveable { mutableStateOf(HomePart.ALL) }
    val all = part == HomePart.ALL
    // The tabs opened last are the most likely ones to go back to
    val openTabs = tabs.filterNot { it.isStartPage }.asReversed().let { if (all) it.take(2) else it }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Leaves the row of buttons below in sight, as a sign that there is more
        val heroHeight = (maxHeight - LocalBottomSpace.current - 72.dp).coerceAtLeast(0.dp)
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = LocalBottomSpace.current)) {
            if (isPrivate) {
                item {
                    TopBar(stringResource(R.string.app_name), R.drawable.ic_cactus) {
                        IconAction(R.drawable.ic_download, stringResource(R.string.downloads), onDownloads)
                    }
                }
                item { SearchBox(onSearch) }
                item { PrivateCard() }
            } else {
                item { Box(Modifier.fillMaxWidth().heightIn(min = heroHeight), Alignment.TopCenter) { hero() } }
            }
            if (!isPrivate) item {
                LazyRow(
                    Modifier.padding(vertical = 14.dp).selectableGroup(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(HomePart.entries) { Chip(stringResource(it.text), it == part) { part = it } }
                }
            }
            if (all || part == HomePart.TABS) {
                items(openTabs, key = { "tab ${it.id}" }) { tab ->
                    TabCard(tab, previews[tab.id], current = false, { onSelectTab(tab.id) }, { onCloseTab(tab.id) })
                }
            }
            if ((all || part == HomePart.BOOKMARKS) && bookmarks.isNotEmpty()) {
                if (all) item { SectionTitle(stringResource(R.string.bookmarks)) }
                items(if (all) bookmarks.take(6) else bookmarks, key = { "bookmark ${it.url}" }) {
                    LinkRow(it.title, it.url, onClick = { onOpen(it.url) })
                }
            }
            if ((all || part == HomePart.RECENT) && history.isNotEmpty()) {
                if (all) item { SectionTitle(stringResource(R.string.recent)) }
                items(history.take(if (all) 8 else 50), key = { "recent ${it.url}" }) {
                    LinkRow(it.title, it.url, onClick = { onOpen(it.url) })
                }
            }
            val empty = when (part) {
                HomePart.ALL -> openTabs.isEmpty() && bookmarks.isEmpty() && history.isEmpty()
                HomePart.TABS -> openTabs.isEmpty()
                HomePart.BOOKMARKS -> bookmarks.isEmpty()
                HomePart.RECENT -> history.isEmpty()
            }
            if (empty && !isPrivate) item {
                EmptyState(R.drawable.ic_cactus, stringResource(R.string.home_empty))
            }
        }
    }
}

/** Says what a private tab does, and what it can't do. */
@Composable
private fun PrivateCard() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(24.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_private), null, Modifier.size(32.dp))
            Text(stringResource(R.string.private_tab), style = MaterialTheme.typography.titleLarge)
        }
        Text(stringResource(R.string.private_text))
        Text(stringResource(R.string.private_limits), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ErrorPage(error: PageError, onRetry: () -> Unit) {
    val title = when (error.kind) {
        PageError.Kind.CONNECTION -> R.string.error_connection
        PageError.Kind.CERTIFICATE -> R.string.error_certificate
        PageError.Kind.CRASHED -> R.string.error_crashed
    }
    val text = when (error.kind) {
        PageError.Kind.CONNECTION -> "${displayHost(error.url)}\n${error.detail}"
        PageError.Kind.CERTIFICATE -> stringResource(R.string.error_certificate_text, displayHost(error.url))
        PageError.Kind.CRASHED -> stringResource(R.string.error_crashed_text)
    }
    val color = MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(painterResource(R.drawable.ic_warning), null, Modifier.size(48.dp), tint = color)
        Text(stringResource(title), color = color, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(text, Modifier.fillMaxWidth(), color = color, textAlign = TextAlign.Center)
        Button(onRetry) { Text(stringResource(R.string.try_again)) }
    }
}
