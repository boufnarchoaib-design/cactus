package com.boufnar.cactus.ui

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boufnar.cactus.BrowserViewModel
import com.boufnar.cactus.R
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
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(R.drawable.ic_back, stringResource(R.string.back), onClose)
                Text(
                    title,
                    Modifier.weight(1f).padding(start = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge
                )
                actions()
            }
            content()
        }
    }
}

@Composable
fun LinkRow(
    title: String,
    url: String,
    @DrawableRes icon: Int?,
    onClick: () -> Unit,
    selected: Boolean = false,
    action: (@Composable () -> Unit)? = null
) {
    ListItem(
        headlineContent = { Text(title.ifBlank { displayHost(url) }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = if (url.isEmpty()) null else {
            { Text(url.take(300), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        leadingContent = icon?.let { { Icon(painterResource(it), null) } },
        trailingContent = action,
        colors = ListItemDefaults.colors(
            containerColor = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent
        ),
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun EmptyText(text: String) {
    Text(text, Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun TabsScreen(
    state: BrowserState,
    onSelect: (Long) -> Unit,
    onCloseTab: (Long) -> Unit,
    onCloseAll: () -> Unit,
    onNewTab: () -> Unit,
    onClose: () -> Unit
) {
    OverlayScreen(
        title = stringResource(R.string.tabs),
        onClose = onClose,
        actions = {
            TextButton(onCloseAll) { Text(stringResource(R.string.close_all_tabs)) }
            IconAction(R.drawable.ic_add, stringResource(R.string.new_tab), onNewTab)
        }
    ) {
        val current = state.tabs.indexOfFirst { it.id == state.currentId }.coerceAtLeast(0)
        LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState(current)) {
            items(state.tabs, key = { it.id }) { tab ->
                LinkRow(
                    title = if (tab.isStartPage) stringResource(R.string.new_tab) else tab.title,
                    url = tab.url,
                    icon = null,
                    onClick = { onSelect(tab.id) },
                    selected = tab.id == state.currentId
                ) {
                    IconAction(R.drawable.ic_close, stringResource(R.string.close_tab), { onCloseTab(tab.id) })
                }
            }
        }
    }
}

@Composable
fun BookmarksScreen(
    bookmarks: List<Bookmark>,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClose: () -> Unit
) {
    OverlayScreen(stringResource(R.string.bookmarks), onClose) {
        if (bookmarks.isEmpty()) EmptyText(stringResource(R.string.no_bookmarks))
        LazyColumn(Modifier.fillMaxSize()) {
            items(bookmarks, key = { it.url }) { bookmark ->
                LinkRow(bookmark.title, bookmark.url, icon = null, onClick = { onOpen(bookmark.url) }) {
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
            singleLine = true
        )
        if (entries?.isEmpty() == true) EmptyText(stringResource(R.string.no_history))
        val days = remember(entries) { entries.orEmpty().groupBy { dayName(it.lastVisited) } }
        LazyColumn(Modifier.fillMaxSize()) {
            days.forEach { (day, visits) ->
                item(key = day) {
                    Text(
                        day,
                        Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                items(visits, key = { it.url }) { entry ->
                    LinkRow(entry.title, entry.url, icon = null, onClick = { onOpen(entry.url) }) {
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
fun DownloadsScreen(viewModel: BrowserViewModel, onClose: () -> Unit) {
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
    OverlayScreen(stringResource(R.string.downloads), onClose) {
        if (downloads?.isEmpty() == true) EmptyText(stringResource(R.string.no_downloads))
        LazyColumn(Modifier.fillMaxSize()) {
            items(downloads.orEmpty(), key = { it.id }) { item ->
                ListItem(
                    headlineContent = { Text(item.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
                    supportingContent = { Text(downloadStatus(item)) },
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
    }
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
