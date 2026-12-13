package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.model.SavedCallNote
import io.github.alokdebnath.parlo.core.telecom.ExternalActions

private const val COLLAPSED_LINES = 4

/**
 * The note taken on the call screen, kept with the call on a [CallExtraTile]: Copy, and Edit and
 * Delete in its menu. A long note shows its first lines and opens on a tap. Appears and goes with a fade and a fold, as the row around it does.
 * Delete says so with an Undo; Edit is a dialog with the whole note.
 */
@Composable
internal fun CallNoteLine(
    note: SavedCallNote?,
    onSave: (SavedCallNote, String) -> Unit,
    onDelete: (SavedCallNote) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Kept while it folds away, so the text does not vanish before the space does.
    var shown by remember { mutableStateOf(note) }
    LaunchedEffect(note) { if (note != null) shown = note }
    AnimatedVisibility(
        visible = note != null,
        modifier = modifier,
        enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
        exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
    ) {
        shown?.let { CallNoteContent(it, onSave, onDelete) }
    }
}

@Composable
private fun CallNoteContent(
    note: SavedCallNote,
    onSave: (SavedCallNote, String) -> Unit,
    onDelete: (SavedCallNote) -> Unit,
) {
    val context = LocalContext.current
    val messenger = rememberMessenger()
    val label = stringResource(R.string.feature_recents_note_label)
    val deleted = stringResource(R.string.feature_recents_note_deleted)
    val undo = stringResource(R.string.feature_recents_undo)
    var open by remember(note.id) { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val long = note.text.length > COLLAPSE_HINT_LENGTH || note.text.count { it == '\n' } >= COLLAPSED_LINES
    CallExtraTile(
        label = label,
        copiedLabel = stringResource(R.string.feature_recents_note_copied),
        copyDescription = stringResource(R.string.feature_recents_note_copy),
        moreDescription = stringResource(R.string.feature_recents_note_more_actions),
        onCopy = { ExternalActions.copy(context, label, note.text, sensitive = false) },
        menu = listOf(
            MenuEntry(stringResource(R.string.feature_recents_extra_edit)) { editing = true },
            MenuEntry(stringResource(R.string.feature_recents_extra_delete), destructive = true) {
                onDelete(note)
                messenger.show(deleted, undo) { onSave(note, note.text) }
            },
        ),
        // A long note opens in full, and folds back, with a tap on it.
        onClick = if (long) ({ open = !open }) else null,
        onClickLabel = stringResource(
            if (open) R.string.feature_recents_note_less else R.string.feature_recents_note_more,
        ),
    ) {
        Text(
            note.text,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = if (open) Int.MAX_VALUE else COLLAPSED_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
    EditNoteDialog(editing, note, onDismiss = { editing = false }, onSave = { onSave(note, it) })
}

/** About the length at which a note runs past its first lines. */
private const val COLLAPSE_HINT_LENGTH = 140

@Composable
private fun EditNoteDialog(visible: Boolean, note: SavedCallNote, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    // A fresh field each time the dialog opens, starting from the saved text.
    val state: TextFieldState = rememberTextFieldState(note.text)
    LaunchedEffect(visible) { if (visible) state.setTextAndPlaceCursorAtEnd(note.text) }
    ParloDialog(
        visible = visible,
        onDismiss = onDismiss,
        title = stringResource(R.string.feature_recents_note_edit),
        confirmLabel = stringResource(R.string.feature_recents_note_save),
        onConfirm = {
            onSave(state.text.toString())
            onDismiss()
        },
        confirmEnabled = state.text.isNotBlank(),
    ) {
        ParloTextField(
            state = state,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            hint = stringResource(R.string.feature_recents_note_hint),
            clearDescription = stringResource(R.string.feature_recents_note_clear),
            singleLine = false,
            minLines = 4,
            maxLines = 10,
            backdrop = Backdrop.Overlay,
            autoFocus = true,
        )
    }
}
