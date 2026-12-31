package com.boufnar.cactus.ui

import android.os.Build
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boufnar.cactus.BrowserViewModel
import com.boufnar.cactus.PrivateLock
import com.boufnar.cactus.R
import kotlin.math.roundToInt
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.unit.sp
import com.boufnar.cactus.data.Appearance
import com.boufnar.cactus.data.SearchEngine
import com.boufnar.cactus.data.Wallpaper
import com.boufnar.cactus.update.UpdateState

private const val SOURCE_CODE = "https://github.com/$ACCOUNT/cactus"

@Composable
fun SettingsScreen(viewModel: BrowserViewModel, onClose: () -> Unit, onLeave: () -> Unit) {
    val selected by viewModel.searchEngine.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.searchSuggestionsOn.collectAsStateWithLifecycle()
    val glass by viewModel.glass.collectAsStateWithLifecycle()
    val wallpaper by viewModel.wallpaper.collectAsStateWithLifecycle()
    val textSize by viewModel.textSize.collectAsStateWithLifecycle()
    val darkPages by viewModel.darkPages.collectAsStateWithLifecycle()
    val lockPrivate by viewModel.lockPrivate.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val appearance by viewModel.appearance.collectAsStateWithLifecycle()
    val accent by viewModel.accent.collectAsStateWithLifecycle()
    val siteChoices by viewModel.siteChoices.collectAsStateWithLifecycle()
    var chooseAppearance by remember { mutableStateOf(false) }
    var chooseColor by remember { mutableStateOf(false) }
    var showSites by remember { mutableStateOf(false) }
    var chooseTextSize by remember { mutableStateOf(false) }
    var chooseWallpaper by remember { mutableStateOf(false) }
    var chooseEngine by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }

    OverlayScreen(stringResource(R.string.settings), onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = LocalBottomSpace.current)) {
            SettingsGroup(R.string.general) {
                SettingsItem(
                    R.drawable.ic_search, stringResource(R.string.search_engine), selected.label,
                    Modifier.clickable { chooseEngine = true }
                )
                SettingsItem(
                    R.drawable.ic_fill_in, stringResource(R.string.search_suggestions),
                    stringResource(R.string.search_suggestions_text, selected.label),
                    Modifier.toggleable(searchSuggestions, role = Role.Switch, onValueChange = viewModel::setSearchSuggestions)
                ) { Switch(searchSuggestions, onCheckedChange = null) }
                SettingsItem(
                    R.drawable.ic_globe, stringResource(R.string.default_browser), stringResource(R.string.default_browser_text),
                    Modifier.clickable { openDefaultApps(context) }
                )
            }
            SettingsGroup(R.string.blocking) { BlockingSettingsItems(viewModel) }
            SettingsGroup(R.string.bookmarks) { BookmarkFileItems(viewModel) }
            SettingsGroup(R.string.look) {
                SettingsItem(
                    R.drawable.ic_moon, stringResource(R.string.appearance), stringResource((appearance ?: Appearance.SYSTEM).text),
                    Modifier.clickable { chooseAppearance = true }
                )
                SettingsItem(
                    R.drawable.ic_palette, stringResource(R.string.accent), stringResource(R.string.accent_text),
                    Modifier.clickable { chooseColor = true }
                ) { Box(Modifier.size(28.dp).background(accent?.let { Color(it) } ?: DEFAULT_ACCENT, CircleShape)) }
                SettingsItem(
                    R.drawable.ic_home, stringResource(R.string.wallpaper), stringResource(wallpaper.text),
                    Modifier.clickable { chooseWallpaper = true }
                )
                SettingsItem(
                    R.drawable.ic_text_size, stringResource(R.string.text_size), stringResource(R.string.percent, textSize),
                    Modifier.clickable { chooseTextSize = true }
                )
                if (viewModel.engine.canDarken) SettingsItem(
                    R.drawable.ic_globe, stringResource(R.string.dark_pages), stringResource(R.string.dark_pages_text),
                    Modifier.toggleable(darkPages, role = Role.Switch, onValueChange = viewModel::setDarkPages)
                ) { Switch(darkPages, onCheckedChange = null) }
                SettingsItem(
                    R.drawable.ic_glass, stringResource(R.string.glass), stringResource(R.string.glass_text),
                    Modifier.toggleable(glass, role = Role.Switch, onValueChange = viewModel::setGlass)
                ) { Switch(glass, onCheckedChange = null) }
            }
            SettingsGroup(R.string.privacy) {
                if (PrivateLock.supported && viewModel.engine.canBePrivate) SettingsItem(
                    R.drawable.ic_lock, stringResource(R.string.lock_private), stringResource(R.string.lock_private_text),
                    Modifier.toggleable(lockPrivate, role = Role.Switch) { on ->
                        if (activity == null) return@toggleable
                        // Asked for both ways: to see that it works, and so nobody else can switch it off
                        if (PrivateLock.hasScreenLock(activity)) PrivateLock.ask(activity) { viewModel.setLockPrivate(on) }
                        else viewModel.showMessage(R.string.no_screen_lock)
                    }
                ) { Switch(lockPrivate, onCheckedChange = null) }
                SettingsItem(
                    R.drawable.ic_camera, stringResource(R.string.site_permissions), stringResource(R.string.site_permissions_text),
                    Modifier.clickable { showSites = true }
                )
                SettingsItem(
                    R.drawable.ic_delete, stringResource(R.string.clear_data), stringResource(R.string.clear_data_text),
                    Modifier.clickable { confirmClear = true }
                )
            }
            SettingsGroup(R.string.about) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(72.dp)
                    Column {
                        Text(
                            stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold
                        )
                        Text(stringResource(R.string.made_by, AUTHOR), fontWeight = FontWeight.Medium)
                        Text(
                            stringResource(R.string.version, version.orEmpty()),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                if (viewModel.canUpdate) UpdateItem(viewModel)
                SettingsItem(
                    R.drawable.ic_open, stringResource(R.string.source_code), "github.com/$ACCOUNT/cactus",
                    Modifier.clickable {
                        viewModel.openInNewTab(SOURCE_CODE)
                        onLeave()
                    }
                )
            }
        }
    }

    if (chooseEngine) {
        AlertDialog(
            onDismissRequest = { chooseEngine = false },
            title = { Text(stringResource(R.string.search_engine)) },
            text = {
                Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                    SearchEngine.entries.forEach { engine ->
                        Row(
                            Modifier.fillMaxWidth().height(52.dp).selectable(engine == selected, role = Role.RadioButton) {
                                viewModel.setSearchEngine(engine)
                                chooseEngine = false
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(engine == selected, onClick = null)
                            Text(
                                engine.label, Modifier.padding(start = 16.dp),
                                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton({ chooseEngine = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (chooseAppearance) {
        AlertDialog(
            onDismissRequest = { chooseAppearance = false },
            title = { Text(stringResource(R.string.appearance)) },
            text = {
                Column(Modifier.selectableGroup()) {
                    Appearance.entries.forEach { choice ->
                        val selected = choice == appearance
                        Row(
                            Modifier.fillMaxWidth().height(52.dp).selectable(selected, role = Role.RadioButton) {
                                chooseAppearance = false
                                viewModel.setAppearance(choice)
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected, onClick = null)
                            Text(
                                stringResource(choice.text), Modifier.padding(start = 16.dp),
                                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton({ chooseAppearance = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (chooseColor) {
        ColorPicker(
            accent,
            onSave = {
                chooseColor = false
                viewModel.setAccent(it)
            },
            onClose = { chooseColor = false }
        )
    }

    if (showSites) SiteChoicesDialog(siteChoices.orEmpty(), viewModel::forgetSiteChoice) { showSites = false }

    if (chooseTextSize) {
        var size by remember { mutableIntStateOf(textSize) }
        AlertDialog(
            onDismissRequest = { chooseTextSize = false },
            title = { Text(stringResource(R.string.text_size)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.text_size_example), fontSize = 16.sp * (size / 100f), lineHeight = 22.sp * (size / 100f))
                    Slider(
                        size.toFloat(), { size = (it / 10).roundToInt() * 10 }, Modifier.padding(top = 16.dp),
                        valueRange = 50f..200f, steps = 14
                    )
                    Text(stringResource(R.string.percent, size), Modifier.align(Alignment.CenterHorizontally))
                }
            },
            confirmButton = {
                TextButton({
                    chooseTextSize = false
                    viewModel.setTextSize(size)
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton({ chooseTextSize = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (chooseWallpaper) {
        AlertDialog(
            onDismissRequest = { chooseWallpaper = false },
            title = { Text(stringResource(R.string.wallpaper)) },
            text = {
                Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                    Wallpaper.entries.forEach { choice ->
                        Row(
                            Modifier.fillMaxWidth().height(72.dp).selectable(choice == wallpaper, role = Role.RadioButton) {
                                viewModel.setWallpaper(choice)
                                chooseWallpaper = false
                            },
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(choice == wallpaper, onClick = null)
                            Text(
                                stringResource(choice.text), Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge
                            )
                            HomeWallpaper(choice, Modifier.size(56.dp, 64.dp).clip(RoundedCornerShape(12.dp)))
                        }
                    }
                }
            },
            confirmButton = { TextButton({ chooseWallpaper = false }) { Text(stringResource(R.string.cancel)) } }
        )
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

private val Appearance.text: Int
    @StringRes get() = when (this) {
        Appearance.SYSTEM -> R.string.appearance_system
        Appearance.LIGHT -> R.string.light_mode
        Appearance.DARK -> R.string.dark_mode
    }

private val Wallpaper.text: Int
    @StringRes get() = when (this) {
        Wallpaper.DUNES -> R.string.wallpaper_dunes
        Wallpaper.SUNSET -> R.string.wallpaper_sunset
        Wallpaper.NIGHT -> R.string.wallpaper_night
        Wallpaper.NONE -> R.string.wallpaper_none
    }

@Composable
private fun BookmarkFileItems(viewModel: BrowserViewModel) {
    var explain by remember { mutableStateOf(false) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) viewModel.importBookmarks(file)
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { file ->
        if (file != null) viewModel.exportBookmarks(file)
    }
    fun launch(start: () -> Unit) = try {
        start()
    } catch (_: ActivityNotFoundException) {
        viewModel.showMessage(R.string.no_app_for_file)
    }
    SettingsItem(
        R.drawable.ic_download, stringResource(R.string.import_bookmarks), stringResource(R.string.import_text),
        Modifier.clickable { explain = true }
    )
    SettingsItem(
        R.drawable.ic_upload, stringResource(R.string.export_bookmarks), stringResource(R.string.export_text),
        Modifier.clickable { launch { save.launch("cactus-bookmarks.html") } }
    )
    if (explain) {
        AlertDialog(
            onDismissRequest = { explain = false },
            title = { Text(stringResource(R.string.import_bookmarks)) },
            text = { Text(stringResource(R.string.import_help), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton({
                    explain = false
                    // Some file apps don't know the type of these files, so all can be chosen
                    launch { open.launch(arrayOf("*/*")) }
                }) { Text(stringResource(R.string.choose_file)) }
            },
            dismissButton = { TextButton({ explain = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

/** Looks for a new version, and installs it when there is one. */
@Composable
private fun UpdateItem(viewModel: BrowserViewModel) {
    val state by viewModel.update.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val current = state
    val release = when (current) {
        is UpdateState.Available -> current.release
        is UpdateState.Installing -> current.release
        is UpdateState.Failed -> current.release
        else -> null
    }
    // Android wants the user to allow installations from Cactus once
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (release != null && context.packageManager.canRequestPackageInstalls()) viewModel.installUpdate(release)
    }
    val waiting = current is UpdateState.Checking || current is UpdateState.Downloading
    SettingsItem(
        R.drawable.ic_download,
        if (release == null) stringResource(R.string.check_updates) else stringResource(R.string.install_update, release.version),
        when (current) {
            UpdateState.Idle -> null
            UpdateState.Checking -> stringResource(R.string.update_checking)
            UpdateState.UpToDate -> stringResource(R.string.update_none)
            is UpdateState.Available -> stringResource(R.string.update_text)
            is UpdateState.Downloading -> stringResource(R.string.update_downloading, current.version, current.percent)
            is UpdateState.Installing -> stringResource(R.string.update_installing)
            is UpdateState.Failed -> stringResource(if (release == null) R.string.update_check_failed else R.string.update_failed)
        },
        Modifier.clickable(enabled = !waiting) {
            when {
                release == null -> viewModel.checkForUpdate()
                context.packageManager.canRequestPackageInstalls() -> viewModel.installUpdate(release)
                else -> allow.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()))
            }
        }
    )
}

private fun openDefaultApps(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

/** Settings that belong together, on a card of their own. */
@Composable
private fun SettingsGroup(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) {
    SettingsHeading(title)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        content = content
    )
}

@Composable
fun SettingsItem(
    @DrawableRes icon: Int?, title: String, text: String?, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null
) {
    ListItem(
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = text?.let { { Text(it) } },
        leadingContent = icon?.let { { Icon(painterResource(it), null) } },
        trailingContent = action,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier
    )
}

/** Shown on Home until it is closed. */
@Composable
fun WelcomeCard(onClose: () -> Unit) {
    val context = LocalContext.current
    val roles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) remember { context.getSystemService(RoleManager::class.java) } else null
    // Android only answers this request when it is waited for
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onClose() }
    Column(
        Modifier
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(52.dp)
            Column {
                Text(
                    stringResource(R.string.welcome), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.made_by, AUTHOR),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        Tip(R.drawable.ic_search, R.string.welcome_search)
        Tip(R.drawable.ic_copy, R.string.welcome_tabs)
        Tip(R.drawable.ic_shield, R.string.welcome_shield)
        Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roles != null &&
                roles.isRoleAvailable(RoleManager.ROLE_BROWSER) && !roles.isRoleHeld(RoleManager.ROLE_BROWSER)
            ) {
                TextButton({ ask.launch(roles.createRequestRoleIntent(RoleManager.ROLE_BROWSER)) }) {
                    Text(stringResource(R.string.make_default))
                }
            }
            Button(onClose) { Text(stringResource(R.string.got_it)) }
        }
    }
}

@Composable
private fun Tip(@DrawableRes icon: Int, @StringRes text: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun SettingsHeading(@StringRes text: Int) {
    Text(
        stringResource(text),
        Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 10.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
}
