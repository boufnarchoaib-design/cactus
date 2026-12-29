package com.boufnar.cactus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.R
import com.boufnar.cactus.data.Suggestion

/** Covers the page while an address is typed, with matches from the history and bookmarks. */
@Composable
fun AddressEditor(
    url: String,
    suggest: suspend (String) -> List<Suggestion>,
    onGo: (String) -> Unit,
    onClose: () -> Unit
) {
    // Starts selected, so typing replaces the old address
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(url, TextRange(0, url.length)))
    }
    var suggestions by remember { mutableStateOf(emptyList<Suggestion>()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(field.text) {
        suggestions = if (field.text == url) emptyList() else suggest(field.text)
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            // The best match sits right above the keyboard
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true) {
                items(suggestions, key = { it.url }) { item ->
                    LinkRow(
                        title = item.title,
                        url = item.url,
                        icon = if (item.bookmarked) R.drawable.ic_bookmark else R.drawable.ic_history,
                        onClick = { onGo(item.url) }
                    )
                }
            }
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                modifier = Modifier.fillMaxWidth().padding(12.dp).focusRequester(focus),
                placeholder = { Text(stringResource(R.string.address_hint)) },
                trailingIcon = {
                    if (field.text.isEmpty()) IconAction(R.drawable.ic_close, stringResource(R.string.close), onClose)
                    else IconAction(R.drawable.ic_close, stringResource(R.string.clear), { field = TextFieldValue() })
                },
                textStyle = MaterialTheme.typography.bodyLarge,
                shape = CircleShape,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(onGo = { if (field.text.isNotBlank()) onGo(field.text) })
            )
        }
    }
}
