package com.boufnar.cactus.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.R
import com.boufnar.cactus.data.Suggestion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow

/** In a private tab, asks the keyboard not to learn from what is typed in [content]. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PrivateKeyboard(isPrivate: Boolean, content: @Composable () -> Unit) {
    InterceptPlatformTextInput({ request, next ->
        next.startInputMethod(object : PlatformTextInputMethodRequest {
            override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                val connection = request.createInputConnection(outAttributes)
                if (isPrivate) outAttributes.imeOptions = outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                return connection
            }
        })
    }, content)
}

/** Covers the page while an address is typed, with matches from the history and bookmarks, and searches from the search engine. */
@Composable
fun AddressEditor(
    url: String,
    isPrivate: Boolean,
    suggest: suspend (String) -> List<Suggestion>,
    suggestSearches: suspend (String) -> List<String>,
    /** Null when voice search isn't possible. */
    onVoice: (() -> Unit)?,
    onCopied: () -> Unit,
    onGo: (String) -> Unit,
    onClose: () -> Unit
) {
    // Starts selected, so typing replaces the old address
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(url, TextRange(0, url.length)))
    }
    var suggestions by remember { mutableStateOf(emptyList<Suggestion>()) }
    var searches by remember { mutableStateOf(emptyList<String>()) }
    val focus = remember { FocusRequester() }
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    // Only asks whether there is something, without reading it
    val canPaste = remember {
        context.getSystemService(ClipboardManager::class.java).primaryClipDescription?.hasMimeType("text/*") == true
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(field.text) {
        // Until something is typed, the pages used most are the best guess
        suggestions = suggest(if (field.text == url) "" else field.text)
    }
    LaunchedEffect(field.text) {
        if (field.text == url || field.text.isBlank()) {
            searches = emptyList()
        } else {
            // Waits for a pause, so not every letter is sent. The old ones stay until then, or the list would flicker.
            delay(200)
            searches = suggestSearches(field.text)
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            PrivateKeyboard(isPrivate) { TextField(
                value = field,
                onValueChange = { field = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).focusRequester(focus),
                leadingIcon = { IconAction(R.drawable.ic_back, stringResource(R.string.back), onClose) },
                placeholder = { Text(stringResource(R.string.address_hint)) },
                trailingIcon = {
                    if (field.text.isNotEmpty()) IconAction(R.drawable.ic_close, stringResource(R.string.clear), { field = TextFieldValue() })
                    else if (onVoice != null) IconAction(R.drawable.ic_mic, stringResource(R.string.voice_search), onVoice)
                },
                textStyle = MaterialTheme.typography.bodyLarge,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(onGo = { if (field.text.isNotBlank()) onGo(field.text) })
            ) }
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (canPaste) PillButton(R.drawable.ic_paste, stringResource(R.string.paste)) {
                    scope.launch {
                        val data = clipboard.getClipEntry()?.clipData ?: return@launch
                        val text = data.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                        field = TextFieldValue(text, TextRange(text.length))
                    }
                }
                if (url.isNotEmpty()) {
                    PillButton(R.drawable.ic_copy, stringResource(R.string.copy_link)) {
                        scope.launch {
                            clipboard.setClipEntry(ClipData.newPlainText("", url).toClipEntry())
                            // Newer versions of Android show this themselves
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) onCopied()
                        }
                    }
                    PillButton(R.drawable.ic_share, stringResource(R.string.share)) { shareLink(context, url) }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                // Leaves space for the searches above the keyboard
                val pages = if (searches.isEmpty()) suggestions else suggestions.take(3)
                items(pages, key = { "page ${it.url}" }) { item ->
                    LinkRow(
                        title = item.title,
                        url = item.url,
                        icon = if (item.bookmarked) R.drawable.ic_bookmark else R.drawable.ic_history,
                        onClick = { onGo(item.url) }
                    ) {
                        IconAction(
                            R.drawable.ic_fill_in, stringResource(R.string.fill_in),
                            { field = TextFieldValue(item.url, TextRange(item.url.length)) }
                        )
                    }
                }
                items(searches, key = { "search $it" }) { text ->
                    ListItem(
                        headlineContent = { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingContent = { Icon(painterResource(R.drawable.ic_search), null) },
                        trailingContent = {
                            IconAction(
                                R.drawable.ic_fill_in, stringResource(R.string.fill_in),
                                { field = TextFieldValue(text, TextRange(text.length)) }
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onGo(text) }
                    )
                }
            }
        }
    }
}
