package com.boufnar.cactus.ui

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boufnar.cactus.BrowserViewModel
import com.boufnar.cactus.R
import com.boufnar.cactus.adblock.AdBlocker
import com.boufnar.cactus.data.BlockingSettings
import com.boufnar.cactus.engine.TabInfo
import java.util.Date

/** What was blocked on the current page, and the switch for its site. */
@Composable
fun ShieldDialog(
    tab: TabInfo,
    blocking: BlockingSettings,
    onBlockHere: (Boolean) -> Unit,
    onSettings: () -> Unit,
    onClose: () -> Unit
) {
    val blockHere = !AdBlocker.isAllowed(tab.url, blocking.allowedSites)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(displayHost(tab.url)) },
        text = {
            if (!blocking.enabled) {
                Text(stringResource(R.string.blocking_off_everywhere))
            } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (blockHere) pluralStringResource(R.plurals.requests_blocked, tab.blocked, tab.blocked)
                    else stringResource(R.string.blocking_off_here)
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(blockHere, role = Role.Switch, onValueChange = onBlockHere),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.block_on_site),
                        Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Switch(blockHere, onCheckedChange = null)
                }
                if (blockHere) Text(stringResource(R.string.site_broken_hint))
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
        dismissButton = {
            if (!blocking.enabled) TextButton(onSettings) { Text(stringResource(R.string.settings)) }
        }
    )
}

/** The ad blocking part of the settings. */
@Composable
fun BlockingSettingsItems(viewModel: BrowserViewModel) {
    val blocking by viewModel.blocking.collectAsStateWithLifecycle()
    val date by viewModel.filterDate.collectAsStateWithLifecycle()
    val updating by viewModel.updatingFilters.collectAsStateWithLifecycle()
    val context = LocalContext.current

    ListItem(
        headlineContent = { Text(stringResource(R.string.blocking)) },
        supportingContent = { Text(stringResource(R.string.blocking_text)) },
        trailingContent = { Switch(blocking.enabled, onCheckedChange = null) },
        modifier = Modifier.toggleable(blocking.enabled, role = Role.Switch, onValueChange = viewModel::setBlocking)
    )
    if (!blocking.enabled) return
    ListItem(
        headlineContent = { Text(stringResource(R.string.update_filters)) },
        supportingContent = {
            Text(
                when {
                    updating -> stringResource(R.string.filters_updating)
                    date == 0L -> stringResource(R.string.filters_loading)
                    else -> stringResource(
                        R.string.filters_date, DateFormat.getMediumDateFormat(context).format(Date(date))
                    )
                }
            )
        },
        modifier = Modifier.clickable(enabled = !updating, onClick = viewModel::updateFilters)
    )
    if (blocking.allowedSites.isNotEmpty()) {
        SettingsHeading(R.string.allowed_sites)
        blocking.allowedSites.sorted().forEach { site ->
            ListItem(
                headlineContent = { Text(site) },
                trailingContent = {
                    IconAction(
                        R.drawable.ic_delete,
                        stringResource(R.string.block_again, site),
                        { viewModel.forgetAllowedSite(site) }
                    )
                }
            )
        }
    }
    Text(
        stringResource(R.string.filters_licence),
        Modifier.padding(16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall
    )
}
