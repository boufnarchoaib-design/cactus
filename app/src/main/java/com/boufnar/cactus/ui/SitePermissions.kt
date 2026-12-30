package com.boufnar.cactus.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boufnar.cactus.BrowserViewModel
import com.boufnar.cactus.R
import com.boufnar.cactus.data.SiteChoice
import com.boufnar.cactus.engine.Prompt
import com.boufnar.cactus.engine.SitePermission

/** What Android has to allow Cactus first. One of them is enough. */
private val SitePermission.android: List<String>
    get() = when (this) {
        SitePermission.CAMERA -> listOf(Manifest.permission.CAMERA)
        SitePermission.MICROPHONE -> listOf(Manifest.permission.RECORD_AUDIO)
        // Android lets the user choose between the exact and the rough place only when both are asked for
        SitePermission.LOCATION -> listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    }

private fun SitePermission.isGranted(context: Context) =
    android.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

/** Asks the user unless the choice was saved, and then Android asks if it has to. */
@Composable
fun SitePermissionDialog(viewModel: BrowserViewModel, prompt: Prompt.UsePermission) {
    val context = LocalContext.current
    val engine = viewModel.engine
    val choices by viewModel.siteChoices.collectAsStateWithLifecycle()
    var remembering by remember(prompt) { mutableStateOf(false) }
    var allowed by remember(prompt) { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val granted = prompt.wants.all { it.isGranted(context) }
        engine.answerPermission(prompt, granted)
        if (!granted) viewModel.tellPhoneRefused()
    }

    fun allow() {
        allowed = true
        val missing = prompt.wants.filterNot { it.isGranted(context) }.flatMap { it.android }
        if (missing.isEmpty()) engine.answerPermission(prompt, true) else launcher.launch(missing.toTypedArray())
    }

    // Null until the saved choices were read
    val all = choices ?: return
    val saved = remember(prompt) {
        val here = if (prompt.isPrivate) emptyList() else all.filter { it.site == prompt.site }
        val answers = prompt.wants.map { want -> here.find { it.permission == want.name }?.allowed }
        when {
            answers.any { it == false } -> false
            answers.all { it == true } -> true
            else -> null
        }
    }
    LaunchedEffect(prompt) {
        if (saved == true) allow()
        if (saved == false) engine.answerPermission(prompt, false)
    }
    if (saved != null || allowed) return

    fun decide(allow: Boolean) {
        if (remembering) viewModel.saveSiteChoice(prompt.site, prompt.wants, allow)
        if (allow) allow() else engine.answerPermission(prompt, false)
    }
    AlertDialog(
        onDismissRequest = { engine.answerPermission(prompt, false) },
        title = { Text(stringResource(question(prompt.wants), prompt.site.removePrefix("https://"))) },
        // Private tabs leave nothing behind
        text = if (prompt.isPrivate) null else {
            {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(remembering, role = Role.Checkbox) { remembering = it },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(remembering, onCheckedChange = null)
                    Text(stringResource(R.string.remember_choice), style = MaterialTheme.typography.bodyLarge)
                }
            }
        },
        confirmButton = { TextButton({ decide(true) }) { Text(stringResource(R.string.allow)) } },
        dismissButton = { TextButton({ decide(false) }) { Text(stringResource(R.string.refuse)) } }
    )
}

@StringRes
private fun question(wants: Set<SitePermission>): Int = when {
    SitePermission.LOCATION in wants -> R.string.ask_location
    wants.size > 1 -> R.string.ask_camera_microphone
    SitePermission.CAMERA in wants -> R.string.ask_camera
    else -> R.string.ask_microphone
}

/** The saved choices, which can be deleted here. */
@Composable
fun SiteChoicesDialog(choices: List<SiteChoice>, onForget: (SiteChoice) -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.site_permissions)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (choices.isEmpty()) Text(stringResource(R.string.no_site_permissions))
                choices.sortedWith(compareBy({ it.site }, { it.permission })).forEach { choice ->
                    val name = stringResource(
                        when (choice.permission) {
                            SitePermission.CAMERA.name -> R.string.camera
                            SitePermission.MICROPHONE.name -> R.string.microphone
                            else -> R.string.location
                        }
                    )
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                choice.site.removePrefix("https://"),
                                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge
                            )
                            Text(stringResource(if (choice.allowed) R.string.site_allowed else R.string.site_refused, name))
                        }
                        IconAction(
                            R.drawable.ic_delete, stringResource(R.string.forget_choice, name, choice.site), { onForget(choice) }
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } }
    )
}
