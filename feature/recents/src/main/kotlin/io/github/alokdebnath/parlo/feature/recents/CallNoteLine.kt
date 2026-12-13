package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.model.SavedCallNote
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import kotlinx.coroutines.delay

private const val COPIED_MILLIS = 2_000L
private const val COLLAPSED_LINES = 4

/**
 * The note taken on the call screen, kept with the call: its text, and Copy, Edit and Delete as
 * quiet icons under it (as for the digits typed during a call). A long note shows its first lines
 * and opens on a tap. Appears and goes with a fade and a fold, as the row around it does.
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
    val haptics = rememberHaptics()
    val messenger = rememberMessenger()
    val label = stringResource(R.string.feature_recents_note_label)
    val deleted = stringResource(R.string.feature_recents_note_deleted)
    val undo = stringResource(R.string.feature_recents_undo)
    var copied by remember(note.id) { mutableStateOf(false) }
    var open by remember(note.id) { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(COPIED_MILLIS)
            copied = false
        }
    }
    Column(Modifier.fillMaxWidth().animateContentSize(ParloMotion.standard()).padding(top = 12.dp)) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            AnimatedContent(
                targetState = copied,
                transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                label = "note label",
            ) { done ->
                Text(
                    if (done) stringResource(R.string.feature_recents_note_copied) else label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Text(
                note.text,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = if (open) Int.MAX_VALUE else COLLAPSED_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.animateContentSize(ParloMotion.standard()),
            )
        }
        // Pulled left so the first icon's glyph lines up with the text above it.
        Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(
                targetState = copied,
                transitionSpec = {
                    (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy(), initialScale = 0.7f)) togetherWith
                        fadeOut(ParloMotion.standard())
                },
                label = "note copy icon",
            ) { done ->
                ParloIconButton(
                    icon = if (done) ParloIcons.Check else ParloIcons.Copy,
                    contentDescription = stringResource(R.string.feature_recents_note_copy),
                    onClick = {
                        ExternalActions.copy(context, label, note.text, sensitive = false)
                        haptics.confirm()
                        copied = true
                    },
                )
            }
            ParloIconButton(
                ParloIcons.PencilSimple,
                stringResource(R.string.feature_recents_note_edit),
                { editing = true },
            )
            ParloIconButton(
                ParloIcons.Trash,
                stringResource(R.string.feature_recents_note_delete),
                {
                    onDelete(note)
                    messenger.show(deleted, undo) { onSave(note, note.text) }
                },
            )
            if (note.text.length > COLLAPSE_HINT_LENGTH || note.text.count { it == '\n' } >= COLLAPSED_LINES) {
                ParloIconButton(
                    if (open) ParloIcons.CaretUp else ParloIcons.CaretDown,
                    stringResource(
                        if (open) R.string.feature_recents_note_less else R.string.feature_recents_note_more,
                    ),
                    { open = !open },
                )
            }
        }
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
