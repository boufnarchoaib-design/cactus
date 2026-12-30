package com.boufnar.cactus.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.PrivateLock
import com.boufnar.cactus.R

/** Takes the place of the private tabs until the user proves who they are. */
@Composable
fun LockScreen(onUnlocked: () -> Unit, onNormalTabs: () -> Unit, onClosePrivate: () -> Unit) {
    val activity = LocalActivity.current
    fun ask() {
        if (activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) PrivateLock.ask(activity, onUnlocked)
    }
    LaunchedEffect(Unit) { ask() }
    BackHandler { activity?.moveTaskToBack(true) }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(painterResource(R.drawable.ic_private), null, Modifier.size(56.dp))
            Text(
                stringResource(R.string.private_locked), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge
            )
            Button(::ask) { Text(stringResource(R.string.unlock)) }
            TextButton(onNormalTabs) { Text(stringResource(R.string.show_normal_tabs)) }
            TextButton(onClosePrivate) { Text(stringResource(R.string.close_private_tabs)) }
        }
    }
}
