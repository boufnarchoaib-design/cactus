package com.boufnar.cactus.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boufnar.cactus.BrowserViewModel
import com.boufnar.cactus.R
import com.boufnar.cactus.data.SearchEngine

private const val AUTHOR = "ch-b-dev"
private const val SOURCE_CODE = "https://github.com/$AUTHOR/cactus"

@Composable
fun SettingsScreen(viewModel: BrowserViewModel, onClose: () -> Unit, onLeave: () -> Unit) {
    val selected by viewModel.searchEngine.collectAsStateWithLifecycle()
    val glass by viewModel.glass.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }

    OverlayScreen(stringResource(R.string.settings), onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = LocalBottomSpace.current)) {
            SettingsHeading(R.string.search_engine)
            SearchEngine.entries.forEach { engine ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .selectable(engine == selected, role = Role.RadioButton) { viewModel.setSearchEngine(engine) }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(engine == selected, onClick = null)
                    Text(engine.label, Modifier.padding(start = 16.dp))
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            BlockingSettingsItems(viewModel)
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            ListItem(
                headlineContent = { Text(stringResource(R.string.glass)) },
                supportingContent = { Text(stringResource(R.string.glass_text)) },
                trailingContent = { Switch(glass, onCheckedChange = null) },
                modifier = Modifier.toggleable(glass, role = Role.Switch, onValueChange = viewModel::setGlass)
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.default_browser)) },
                supportingContent = { Text(stringResource(R.string.default_browser_text)) },
                modifier = Modifier.clickable {
                    try {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                    } catch (_: ActivityNotFoundException) {
                        context.startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.clear_data)) },
                supportingContent = { Text(stringResource(R.string.clear_data_text)) },
                modifier = Modifier.clickable { confirmClear = true }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.made_by, AUTHOR)) },
                supportingContent = { Text(stringResource(R.string.source_code)) },
                modifier = Modifier.clickable {
                    viewModel.openInNewTab(SOURCE_CODE)
                    onLeave()
                }
            )
            Text(
                stringResource(R.string.version, version.orEmpty()),
                Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_data_question)) },
            text = { Text(stringResource(R.string.clear_data_warning)) },
            confirmButton = {
                TextButton({
                    confirmClear = false
                    viewModel.clearBrowsingData()
                }) { Text(stringResource(R.string.clear)) }
            },
            dismissButton = { TextButton({ confirmClear = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
fun SettingsHeading(@StringRes text: Int) {
    Text(
        stringResource(text),
        Modifier.padding(16.dp),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
}
