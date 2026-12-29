package com.boufnar.cactus.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.boufnar.cactus.R
import com.boufnar.cactus.engine.TabInfo

@Composable
fun Toolbar(
    tab: TabInfo,
    tabCount: Int,
    canGoBack: Boolean,
    bookmarked: Boolean,
    blockingHere: Boolean,
    onShield: () -> Unit,
    onAddress: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    onNewTab: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpen: (Screen) -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            Box(Modifier.fillMaxWidth().height(3.dp)) {
                if (tab.loading) LinearProgressIndicator({ tab.progress / 100f }, Modifier.fillMaxWidth())
            }
            AddressPill(tab, blockingHere, onShield, onAddress, onReload, onStop)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack, enabled = canGoBack)
                IconAction(R.drawable.ic_forward, stringResource(R.string.forward), onForward, enabled = tab.canGoForward)
                IconAction(R.drawable.ic_add, stringResource(R.string.new_tab), onNewTab)
                TabsButton(tabCount) { onOpen(Screen.TABS) }
                MainMenu(tab, bookmarked, onToggleBookmark, onOpen)
            }
        }
    }
}

@Composable
private fun AddressPill(
    tab: TabInfo,
    blockingHere: Boolean,
    onShield: () -> Unit,
    onAddress: () -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 5.dp)
    ) {
        Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).height(48.dp).clickable(onClick = onAddress).padding(start = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (tab.isStartPage) {
                    Icon(painterResource(R.drawable.ic_search), null, Modifier.size(18.dp))
                    Text(stringResource(R.string.address_hint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    if (tab.committed || tab.error != null) {
                        Icon(
                            painterResource(if (tab.isSecure) R.drawable.ic_lock else R.drawable.ic_warning),
                            stringResource(if (tab.isSecure) R.string.secure else R.string.not_secure),
                            Modifier.size(18.dp)
                        )
                    }
                    // The end of the name is what tells a real site from a fake one
                    Text(displayHost(tab.url), maxLines = 1, overflow = TextOverflow.StartEllipsis)
                }
            }
            if (!tab.isStartPage) ShieldButton(tab.blocked, blockingHere, onShield)
            when {
                tab.isStartPage -> Unit
                tab.loading -> IconAction(R.drawable.ic_close, stringResource(R.string.stop), onStop)
                else -> IconAction(R.drawable.ic_reload, stringResource(R.string.reload), onReload)
            }
        }
    }
}

@Composable
private fun ShieldButton(blocked: Int, on: Boolean, onClick: () -> Unit) {
    val description =
        if (on) pluralStringResource(R.plurals.requests_blocked, blocked, blocked)
        else stringResource(R.string.blocking_off_here)
    Row(
        Modifier
            .height(48.dp)
            .widthIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp)
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(if (on) R.drawable.ic_shield else R.drawable.ic_shield_off), null, Modifier.size(20.dp))
        if (on && blocked > 0) {
            Text(if (blocked > 999) "999+" else blocked.toString(), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun TabsButton(count: Int, onClick: () -> Unit) {
    val description = pluralStringResource(R.plurals.open_tabs, count, count)
    IconButton(onClick) {
        Box(
            Modifier
                .size(22.dp)
                .border(2.dp, LocalContentColor.current, RoundedCornerShape(6.dp))
                .clearAndSetSemantics { contentDescription = description },
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (count > 99) "∞" else count.toString(),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun MainMenu(tab: TabInfo, bookmarked: Boolean, onToggleBookmark: () -> Unit, onOpen: (Screen) -> Unit) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun Item(@DrawableRes icon: Int, text: Int, enabled: Boolean = true, onClick: () -> Unit) {
        DropdownMenuItem(
            text = { Text(stringResource(text)) },
            leadingIcon = { Icon(painterResource(icon), null) },
            enabled = enabled,
            onClick = {
                open = false
                onClick()
            }
        )
    }

    Box {
        IconAction(R.drawable.ic_more, stringResource(R.string.menu), { open = true })
        DropdownMenu(open, onDismissRequest = { open = false }) {
            Item(
                if (bookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
                if (bookmarked) R.string.remove_bookmark else R.string.add_bookmark,
                enabled = !tab.isStartPage,
                onClick = onToggleBookmark
            )
            Item(R.drawable.ic_bookmark, R.string.bookmarks) { onOpen(Screen.BOOKMARKS) }
            Item(R.drawable.ic_history, R.string.history) { onOpen(Screen.HISTORY) }
            Item(R.drawable.ic_download, R.string.downloads) { onOpen(Screen.DOWNLOADS) }
            Item(R.drawable.ic_settings, R.string.settings) { onOpen(Screen.SETTINGS) }
        }
    }
}

@Composable
fun IconAction(@DrawableRes icon: Int, description: String, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick, enabled = enabled) { Icon(painterResource(icon), description) }
}

/** The site's name, without "www.". */
fun displayHost(url: String): String =
    url.toUri().host?.removePrefix("www.")?.ifEmpty { null } ?: url.take(100)
