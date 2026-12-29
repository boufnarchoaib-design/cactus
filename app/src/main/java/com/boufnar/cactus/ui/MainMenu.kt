package com.boufnar.cactus.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.R
import com.boufnar.cactus.engine.TabInfo

/** The menu is part of the browser screen, because glass can't look through a separate window. */
@Composable
fun MainMenu(
    modifier: Modifier,
    tab: TabInfo,
    bookmarked: Boolean,
    onForward: () -> Unit,
    onNewTab: () -> Unit,
    /** Null when private tabs aren't possible. */
    onNewPrivateTab: (() -> Unit)?,
    onShare: () -> Unit,
    onToggleBookmark: () -> Unit,
    onAddShortcut: () -> Unit,
    onOpen: (Screen) -> Unit
) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(modifier.width(240.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
            MenuRow(R.drawable.ic_forward, R.string.forward, enabled = tab.canGoForward, onClick = onForward)
            MenuRow(R.drawable.ic_add, R.string.new_tab, onClick = onNewTab)
            if (onNewPrivateTab != null) MenuRow(R.drawable.ic_private, R.string.new_private_tab, onClick = onNewPrivateTab)
            MenuRow(
                if (bookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
                if (bookmarked) R.string.remove_bookmark else R.string.add_bookmark,
                enabled = !tab.isStartPage,
                onClick = onToggleBookmark
            )
            MenuRow(R.drawable.ic_home, R.string.add_to_home, enabled = !tab.isStartPage, onClick = onAddShortcut)
            MenuRow(R.drawable.ic_share, R.string.share, onClick = onShare)
            MenuRow(R.drawable.ic_bookmark, R.string.bookmarks) { onOpen(Screen.BOOKMARKS) }
            MenuRow(R.drawable.ic_download, R.string.downloads) { onOpen(Screen.DOWNLOADS) }
            MenuRow(R.drawable.ic_history, R.string.history) { onOpen(Screen.HISTORY) }
            MenuRow(R.drawable.ic_settings, R.string.settings) { onOpen(Screen.SETTINGS) }
        }
    }
}

@Composable
private fun MenuRow(@DrawableRes icon: Int, @StringRes text: Int, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 50.dp)
            .padding(horizontal = 20.dp)
            .alpha(if (enabled) 1f else 0.38f),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), null)
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
    }
}
