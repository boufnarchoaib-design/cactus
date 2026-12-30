package com.boufnar.cactus.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.R
import com.boufnar.cactus.engine.FindResult

/** Searches in the page. It is at the top, where the keyboard can't cover it. */
@Composable
fun FindBar(
    modifier: Modifier,
    isPrivate: Boolean,
    found: FindResult,
    onFind: (String) -> Unit,
    onNext: (forward: Boolean) -> Unit,
    onClose: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val color = MaterialTheme.colorScheme.onSurface
    val hint = stringResource(R.string.find_in_page)
    fun next(forward: Boolean) {
        // The keyboard would cover half of the matches
        keyboard?.hide()
        onNext(forward)
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    CompositionLocalProvider(LocalContentColor provides color) {
        Row(modifier.fillMaxWidth().height(ADDRESS_HEIGHT).padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (text.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PrivateKeyboard(isPrivate) {
                    BasicTextField(
                        text,
                        {
                            text = it
                            onFind(it)
                        },
                        Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = hint },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = color),
                        singleLine = true,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { next(true) })
                    )
                }
            }
            if (text.isNotEmpty()) Text("${found.current}/${found.count}", Modifier.padding(horizontal = 8.dp))
            IconAction(R.drawable.ic_up, stringResource(R.string.previous_match), { next(false) }, enabled = found.count > 0)
            IconAction(R.drawable.ic_down, stringResource(R.string.next_match), { next(true) }, enabled = found.count > 0)
            IconAction(R.drawable.ic_close, stringResource(R.string.close_find), onClose)
        }
    }
}
