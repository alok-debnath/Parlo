package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloSheet

/**
 * A message's text, to copy part of it. It opens with everything selected, so the handles are there
 * to drag; a long press on a word starts from that word instead. [onCopy] gets what is selected.
 */
@Composable
internal fun SelectTextSheet(text: String, onCopy: (String) -> Unit, onDismiss: () -> Unit) {
    ParloSheet(onDismiss = onDismiss) { close ->
        val state = remember(text) { TextFieldState(text, TextRange(0, text.length)) }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Text(
            stringResource(R.string.feature_messages_select_text),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
        BasicTextField(
            state = state,
            readOnly = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 32.dp)
                .heightIn(max = MAX_TEXT_HEIGHT)
                .focusRequester(focus),
        )
        ParloButton(
            text = stringResource(R.string.feature_messages_copy),
            // With nothing selected, all of it.
            onClick = {
                val chosen = state.selection.takeUnless { it.collapsed } ?: TextRange(0, text.length)
                close { onCopy(text.substring(chosen.min, chosen.max)) }
            },
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
        )
    }
}

/** A long message scrolls inside the sheet, which keeps the button in reach. */
private val MAX_TEXT_HEIGHT = 360.dp
