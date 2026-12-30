package com.boufnar.cactus.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import android.webkit.WebChromeClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boufnar.cactus.BrowserViewModel
import com.boufnar.cactus.R
import com.boufnar.cactus.engine.Prompt
import kotlinx.coroutines.launch

/** Shows the question a page is asking, if there is one. */
@Composable
fun Prompts(viewModel: BrowserViewModel) {
    val prompt by viewModel.engine.prompt.collectAsStateWithLifecycle()
    // Stays in place without a prompt, because it also receives the chosen files
    FilePicker(viewModel, prompt as? Prompt.ChooseFiles)
    when (val current = prompt) {
        is Prompt.Download -> DownloadDialog(viewModel, current)
        is Prompt.OpenApp -> OpenAppDialog(viewModel, current)
        is Prompt.LinkMenu -> LinkDialog(viewModel, current)
        is Prompt.UsePermission -> key(current) { SitePermissionDialog(viewModel, current) }
        is Prompt.ChooseFiles, null -> Unit
    }
}

@Composable
private fun FilePicker(viewModel: BrowserViewModel, prompt: Prompt.ChooseFiles?) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        val clip = data?.clipData
        val files = when {
            result.resultCode != Activity.RESULT_OK -> emptyList()
            clip != null -> List(clip.itemCount) { clip.getItemAt(it).uri }.filterNotNull()
            else -> listOfNotNull<Uri>(data?.data)
        }
        if (files.isEmpty()) viewModel.engine.dismissPrompt() else viewModel.engine.answerFiles(files)
    }
    LaunchedEffect(prompt) {
        if (prompt == null) return@LaunchedEffect
        val params = prompt.params
        val multiple = params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE
        val intent = params.createIntent().putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)
        try {
            launcher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            viewModel.engine.dismissPrompt()
            viewModel.showMessage(R.string.no_app_for_file)
        }
    }
}

@Composable
private fun DownloadDialog(viewModel: BrowserViewModel, prompt: Prompt.Download) {
    val context = LocalContext.current
    val request = prompt.request
    fun start() {
        viewModel.engine.dismissPrompt()
        viewModel.startDownload(request)
    }

    val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            start()
        } else {
            viewModel.engine.dismissPrompt()
            viewModel.showMessage(R.string.storage_needed)
        }
    }
    AlertDialog(
        onDismissRequest = viewModel.engine::dismissPrompt,
        title = { Text(stringResource(R.string.download_question)) },
        text = {
            Column {
                Text(request.fileName)
                // Files made by the page have no address of their own
                Text(displayHost(if (request.content == null) request.url else request.pageUrl.orEmpty()))
                if (request.size > 0) Text(Formatter.formatShortFileSize(context, request.size))
            }
        },
        confirmButton = {
            TextButton({
                val allowed = Build.VERSION.SDK_INT > Build.VERSION_CODES.Q ||
                    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
                if (allowed) start() else askPermission.launch(permission)
            }) { Text(stringResource(R.string.download)) }
        },
        dismissButton = {
            TextButton(viewModel.engine::dismissPrompt) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun OpenAppDialog(viewModel: BrowserViewModel, prompt: Prompt.OpenApp) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = viewModel.engine::dismissPrompt,
        title = { Text(stringResource(R.string.open_app_question)) },
        text = { Text(stringResource(R.string.open_app_text)) },
        confirmButton = {
            TextButton({
                viewModel.engine.dismissPrompt()
                val opened = try {
                    context.startActivity(prompt.intent)
                    true
                } catch (_: ActivityNotFoundException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
                val fallback = prompt.fallbackUrl
                when {
                    opened -> Unit
                    fallback != null -> viewModel.engine.load(prompt.tabId, fallback)
                    else -> viewModel.showMessage(R.string.no_app_for_link)
                }
            }) { Text(stringResource(R.string.open)) }
        },
        dismissButton = {
            TextButton(viewModel.engine::dismissPrompt) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun LinkDialog(viewModel: BrowserViewModel, menu: Prompt.LinkMenu) {
    val engine = viewModel.engine
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val link = menu.linkUrl
    AlertDialog(
        onDismissRequest = engine::dismissPrompt,
        text = {
            Column {
                Text((link ?: menu.imageUrl).orEmpty(), maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (link != null) {
                    TextButton({
                        engine.dismissPrompt()
                        engine.newTab(link, parentId = menu.tabId, inBackground = true)
                    }) { Text(stringResource(R.string.open_in_new_tab)) }
                    if (engine.canBePrivate && !engine.isPrivate(menu.tabId)) TextButton({
                        engine.dismissPrompt()
                        engine.newTab(link, parentId = menu.tabId, isPrivate = true)
                    }) { Text(stringResource(R.string.open_in_private_tab)) }
                    TextButton({
                        scope.launch {
                            clipboard.setClipEntry(ClipData.newPlainText("", link).toClipEntry())
                            engine.dismissPrompt()
                        }
                    }) { Text(stringResource(R.string.copy_link)) }
                }
                if (menu.imageUrl != null) {
                    TextButton({ engine.downloadImage(menu) }) { Text(stringResource(R.string.download_image)) }
                }
            }
        },
        confirmButton = { TextButton(engine::dismissPrompt) { Text(stringResource(R.string.cancel)) } }
    )
}
