package com.boufnar.cactus.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.R
import com.boufnar.cactus.data.Shortcut
import com.boufnar.cactus.engine.AddressInput

private const val COLUMNS = 5

@Composable
fun HomeTitle() {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_cactus), null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(R.string.app_name), Modifier.semantics { heading() },
            style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Medium
        )
    }
}

/** The parts of the app that are used most. */
@Composable
fun HomeTools(onPrivateTab: (() -> Unit)?, onOpen: (Screen) -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        val part = Modifier.weight(1f)
        if (onPrivateTab != null) Tool(R.drawable.ic_private, stringResource(R.string.private_tabs), part, onPrivateTab)
        Tool(R.drawable.ic_bookmark, stringResource(R.string.bookmarks), part) { onOpen(Screen.BOOKMARKS) }
        Tool(R.drawable.ic_history, stringResource(R.string.history), part) { onOpen(Screen.HISTORY) }
        Tool(R.drawable.ic_download, stringResource(R.string.downloads), part) { onOpen(Screen.DOWNLOADS) }
        Tool(R.drawable.ic_settings, stringResource(R.string.settings), part) { onOpen(Screen.SETTINGS) }
    }
}

@Composable
private fun Tool(@DrawableRes icon: Int, text: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(painterResource(icon), null, Modifier.size(28.dp))
        Label(text)
    }
}

/** The sites the user chose. A long press on one changes or removes it. */
@Composable
fun HomeShortcuts(
    shortcuts: List<Shortcut>,
    onOpen: (String) -> Unit,
    onSave: (old: Shortcut?, new: Shortcut) -> Unit,
    onRemove: (Shortcut) -> Unit
) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Shortcut?>(null) }
    // The empty place at the end is the button that adds one
    val places: List<Shortcut?> = shortcuts + null
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in places.chunked(COLUMNS)) {
            Row(Modifier.fillMaxWidth()) {
                for (shortcut in row) {
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .combinedClickable(
                                role = Role.Button,
                                onLongClickLabel = if (shortcut == null) null else stringResource(R.string.edit_shortcut),
                                onLongClick = if (shortcut == null) null else ({ editing = shortcut }),
                                onClick = { if (shortcut == null) adding = true else onOpen(shortcut.url) }
                            )
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (shortcut == null) {
                            Box(
                                Modifier.size(50.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
                                contentAlignment = Alignment.Center
                            ) { Icon(painterResource(R.drawable.ic_add), null) }
                            Label(stringResource(R.string.add))
                        } else {
                            val name = shortcut.title.ifBlank { displayHost(shortcut.url) }
                            SiteBadge(shortcut.url, 50.dp, name)
                            Label(name)
                        }
                    }
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (adding || editing != null) {
        val old = editing
        fun close() {
            adding = false
            editing = null
        }
        ShortcutDialog(
            old,
            onSave = {
                close()
                onSave(old, it)
            },
            onRemove = {
                close()
                if (old != null) onRemove(old)
            },
            onClose = ::close
        )
    }
}

@Composable
private fun Label(text: String) = Text(
    text, Modifier.padding(horizontal = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
    style = MaterialTheme.typography.labelMedium
)

@Composable
private fun ShortcutDialog(old: Shortcut?, onSave: (Shortcut) -> Unit, onRemove: () -> Unit, onClose: () -> Unit) {
    var title by remember { mutableStateOf(old?.title.orEmpty()) }
    var address by remember { mutableStateOf(old?.url.orEmpty()) }
    // Without a search engine, only real addresses give a result
    val url = AddressInput.toUrl(address, "")?.takeIf(AddressInput::isWebUrl)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(if (old == null) R.string.add_shortcut else R.string.edit_shortcut)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    address, { address = it }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.shortcut_address)) }, singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri)
                )
                OutlinedTextField(
                    title, { title = it.take(40) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.group_name)) }, singleLine = true, shape = RoundedCornerShape(16.dp)
                )
                if (old != null) TextButton(onRemove) { Text(stringResource(R.string.remove_shortcut)) }
            }
        },
        confirmButton = {
            TextButton({ if (url != null) onSave(Shortcut(title.trim(), url)) }, enabled = url != null) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }
    )
}
