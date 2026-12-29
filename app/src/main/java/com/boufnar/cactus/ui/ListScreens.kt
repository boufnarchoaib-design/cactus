package com.boufnar.cactus.ui

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boufnar.cactus.BrowserViewModel
import com.boufnar.cactus.R
import com.boufnar.cactus.TabPreview
import com.boufnar.cactus.data.Bookmark
import com.boufnar.cactus.data.HistoryEntry
import com.boufnar.cactus.engine.BrowserState
import com.boufnar.cactus.engine.DownloadItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** A full screen above the browser, with a title and a back button. */
@Composable
fun OverlayScreen(
    title: String,
    onClose: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.topInsets().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(R.drawable.ic_back, stringResource(R.string.back), onClose)
                Text(
                    title,
                    Modifier.weight(1f).padding(start = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                actions()
            }
            content()
        }
    }
}

/** Keeps clear of everything but the bottom, where lists run on behind the bars. */
@Composable
fun Modifier.topInsets(): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))

@Composable
private fun bottomPadding() = PaddingValues(bottom = LocalBottomSpace.current)

/** Without an [icon], the row starts with the sign of its site. */
@Composable
fun LinkRow(
    title: String,
    url: String,
    onClick: () -> Unit,
    @DrawableRes icon: Int? = null,
    action: (@Composable () -> Unit)? = null
) {
    ListItem(
        headlineContent = {
            Text(
                title.ifBlank { displayHost(url) }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium
            )
        },
        supportingContent = {
            Text(url.take(300).substringAfter("://"), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingContent = { if (icon != null) Icon(painterResource(icon), null) else SiteBadge(url) },
        trailingContent = action,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
fun TabsScreen(
    state: BrowserState,
    previews: Map<Long, TabPreview>,
    onSelect: (Long) -> Unit,
    onCloseTab: (Long) -> Unit,
    onCloseAll: () -> Unit,
    onNewTab: () -> Unit
) {
    var confirm by remember { mutableStateOf(false) }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.close_all_question)) },
            text = { Text(pluralStringResource(R.plurals.open_tabs, state.tabs.size, state.tabs.size)) },
            confirmButton = { TextButton(onCloseAll) { Text(stringResource(R.string.close_all_tabs)) } },
            dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    Surface(Modifier.fillMaxSize()) { Column(Modifier.topInsets()) {
        TopBar(stringResource(R.string.tabs)) {
            if (state.tabs.size > 1) TextButton({ confirm = true }) { Text(stringResource(R.string.close_all_tabs)) }
            IconAction(R.drawable.ic_add, stringResource(R.string.new_tab), onNewTab)
        }
        val current = state.tabs.indexOfFirst { it.id == state.currentId }.coerceAtLeast(0)
        LazyColumn(Modifier.fillMaxSize(), rememberLazyListState(current), contentPadding = bottomPadding()) {
            items(state.tabs, key = { it.id }) { tab ->
                SwipeToDismissBox(
                    state = rememberSwipeToDismissBoxState(),
                    backgroundContent = {},
                    modifier = Modifier.animateItem(),
                    onDismiss = { onCloseTab(tab.id) }
                ) {
                    TabCard(tab, previews[tab.id], tab.id == state.currentId, { onSelect(tab.id) }, { onCloseTab(tab.id) })
                }
            }
        }
    } }
}

@Composable
fun BookmarksScreen(
    bookmarks: List<Bookmark>,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClose: () -> Unit
) {
    OverlayScreen(stringResource(R.string.bookmarks), onClose) {
        if (bookmarks.isEmpty()) EmptyState(R.drawable.ic_bookmark, stringResource(R.string.no_bookmarks))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomPadding()) {
            items(bookmarks, key = { it.url }) { bookmark ->
                LinkRow(bookmark.title, bookmark.url, onClick = { onOpen(bookmark.url) }) {
                    IconAction(
                        R.drawable.ic_delete, stringResource(R.string.remove_bookmark), { onDelete(bookmark.url) }
                    )
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(
    history: (String) -> Flow<List<HistoryEntry>>,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClose: () -> Unit
) {
    var search by rememberSaveable { mutableStateOf("") }
    val entries by remember(search) { history(search) }.collectAsStateWithLifecycle(null)
    OverlayScreen(stringResource(R.string.history), onClose) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text(stringResource(R.string.search_history)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
            shape = CircleShape,
            singleLine = true
        )
        if (entries?.isEmpty() == true) EmptyState(R.drawable.ic_history, stringResource(R.string.no_history))
        val days = remember(entries) { entries.orEmpty().groupBy { dayName(it.lastVisited) } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomPadding()) {
            days.forEach { (day, visits) ->
                item(key = day) {
                    Text(
                        day,
                        Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(visits, key = { it.url }) { entry ->
                    LinkRow(entry.title, entry.url, onClick = { onOpen(entry.url) }) {
                        IconAction(
                            R.drawable.ic_close, stringResource(R.string.remove_from_history), { onDelete(entry.url) }
                        )
                    }
                }
            }
        }
    }
}

/** Today, Yesterday or the date, in the phone's language. */
private fun dayName(time: Long): String =
    DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()

@Composable
fun DownloadsScreen(viewModel: BrowserViewModel) {
    var downloads by remember { mutableStateOf<List<DownloadItem>?>(null) }
    var deleting by remember { mutableStateOf<DownloadItem?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        // The download manager doesn't announce progress
        while (true) {
            downloads = viewModel.downloads()
            delay(1_000)
        }
    }
    Surface(Modifier.fillMaxSize()) { Column(Modifier.topInsets()) {
        TopBar(stringResource(R.string.downloads))
        if (downloads?.isEmpty() == true) EmptyState(R.drawable.ic_download, stringResource(R.string.no_downloads))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomPadding()) {
            items(downloads.orEmpty(), key = { it.id }) { item ->
                ListItem(
                    headlineContent = { Text(item.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
                    supportingContent = { Text(downloadStatus(item)) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_download), null) },
                    trailingContent = {
                        IconAction(R.drawable.ic_delete, stringResource(R.string.delete), { deleting = item })
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(enabled = item.status == DownloadItem.Status.DONE) {
                        viewModel.openDownload(item, context)
                    }
                )
            }
        }
    } }
    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_download_question)) },
            text = { Text(stringResource(R.string.delete_download_text, item.name)) },
            confirmButton = {
                TextButton({
                    deleting = null
                    scope.launch {
                        viewModel.deleteDownload(item.id)
                        downloads = viewModel.downloads()
                    }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton({ deleting = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun downloadStatus(item: DownloadItem): String {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    return when (item.status) {
        DownloadItem.Status.WAITING -> stringResource(R.string.download_waiting)
        DownloadItem.Status.FAILED -> stringResource(R.string.download_failed)
        DownloadItem.Status.DONE -> size(item.received)
        DownloadItem.Status.RUNNING ->
            if (item.total > 0) stringResource(R.string.download_progress, size(item.received), size(item.total))
            else size(item.received)
    }
}
