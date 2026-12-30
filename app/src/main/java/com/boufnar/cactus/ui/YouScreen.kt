package com.boufnar.cactus.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.R
import com.boufnar.cactus.data.HistoryEntry

/** Everything that was kept: history, bookmarks and downloads, and the way to the settings. */
@Composable
fun YouScreen(
    history: List<HistoryEntry>, tabCount: Int, onOpenPage: (String) -> Unit, onOpen: (Screen) -> Unit,
    onDark: (Boolean) -> Unit, onColor: () -> Unit
) {
    val dark = isSystemInDarkTheme()
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.background(Brush.verticalGradient(0f to colors.primary.copy(alpha = 0.22f), 0.3f to colors.surface))) {
            Column(
                Modifier
                    .topInsets()
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = LocalBottomSpace.current)
            ) {
                TopBar(stringResource(R.string.app_name), R.drawable.ic_cactus) {
                    TopActions(tabCount, onOpen)
                }
                SectionTitle(stringResource(R.string.history)) { onOpen(Screen.HISTORY) }
                if (history.isEmpty()) {
                    Text(
                        stringResource(R.string.no_history), Modifier.padding(horizontal = 20.dp), color = colors.onSurfaceVariant
                    )
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(history.take(12), key = { it.url }) { HistoryCard(it) { onOpenPage(it.url) } }
                    }
                }
                SectionTitle(stringResource(R.string.library))
                Column(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .background(colors.surfaceContainerLow, RoundedCornerShape(28.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Tile(R.drawable.ic_bookmark, stringResource(R.string.bookmarks), Modifier.weight(1f)) { onOpen(Screen.BOOKMARKS) }
                        Tile(R.drawable.ic_history, stringResource(R.string.history), Modifier.weight(1f)) { onOpen(Screen.HISTORY) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Tile(R.drawable.ic_download, stringResource(R.string.downloads), Modifier.weight(1f)) { onOpen(Screen.DOWNLOADS) }
                        Tile(R.drawable.ic_settings, stringResource(R.string.settings), Modifier.weight(1f)) { onOpen(Screen.SETTINGS) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Tile(
                            if (dark) R.drawable.ic_sun else R.drawable.ic_moon,
                            stringResource(if (dark) R.string.light_mode else R.string.dark_mode), Modifier.weight(1f)
                        ) { onDark(!dark) }
                        Tile(R.drawable.ic_palette, stringResource(R.string.accent), Modifier.weight(1f), onColor)
                    }
                }
                Text(
                    stringResource(R.string.made_by, AUTHOR),
                    Modifier.fillMaxWidth().padding(24.dp),
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun HistoryCard(entry: HistoryEntry, onClick: () -> Unit) {
    Column(Modifier.width(168.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick)) {
        PagePicture(entry.url, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Text(
            entry.title.ifBlank { displayHost(entry.url) },
            Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
            maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium
        )
        Text(
            displayHost(entry.url), Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp),
            maxLines = 1, overflow = TextOverflow.StartEllipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun Tile(@DrawableRes icon: Int, text: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .height(92.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(painterResource(icon), null, Modifier.size(26.dp))
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

/** A wide search box that opens the address editor. */
@Composable
fun SearchBox(onClick: () -> Unit, height: Dp = 52.dp, onVoice: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .height(height)
            .padding(start = 18.dp, end = if (onVoice == null) 18.dp else 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(22.dp))
        Text(
            stringResource(R.string.address_hint), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge
        )
        if (onVoice != null) IconAction(R.drawable.ic_mic, stringResource(R.string.voice_search), onVoice)
    }
}
