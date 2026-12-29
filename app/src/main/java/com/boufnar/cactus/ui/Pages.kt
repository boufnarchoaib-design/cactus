package com.boufnar.cactus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.R
import com.boufnar.cactus.data.Bookmark
import com.boufnar.cactus.engine.PageError

/** Shown in a new tab. */
@Composable
fun StartPage(bookmarks: List<Bookmark>, bottomSpace: Dp, onOpen: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomSpace), horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            Icon(
                painterResource(R.drawable.ic_cactus),
                contentDescription = null,
                modifier = Modifier.padding(top = 72.dp, bottom = 32.dp).size(96.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        items(bookmarks, key = { it.url }) { bookmark ->
            LinkRow(bookmark.title, bookmark.url, R.drawable.ic_bookmark, onClick = { onOpen(bookmark.url) })
        }
    }
}

@Composable
fun ErrorPage(error: PageError, onRetry: () -> Unit) {
    val title = when (error.kind) {
        PageError.Kind.CONNECTION -> R.string.error_connection
        PageError.Kind.CERTIFICATE -> R.string.error_certificate
        PageError.Kind.CRASHED -> R.string.error_crashed
    }
    val text = when (error.kind) {
        PageError.Kind.CONNECTION -> "${displayHost(error.url)}\n${error.detail}"
        PageError.Kind.CERTIFICATE -> stringResource(R.string.error_certificate_text, displayHost(error.url))
        PageError.Kind.CRASHED -> stringResource(R.string.error_crashed_text)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(painterResource(R.drawable.ic_warning), null, Modifier.size(48.dp))
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(text, Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Button(onRetry) { Text(stringResource(R.string.try_again)) }
    }
}
