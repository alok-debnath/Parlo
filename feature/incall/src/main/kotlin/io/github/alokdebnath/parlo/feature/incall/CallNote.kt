package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.data.notes.CallNotesRepository
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.shineEdge
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn

// A note taken during the call. It has no button of its own: it opens from the ⋮ menu, and only
// once a note exists does a small quiet chip under the caller's name bring it back.

/**
 * The quiet "Note" chip under the caller's name, shown only while the call has a note and the
 * panel is closed. It grows in with a fold and a fade, as everything on this screen does.
 */
@Composable
internal fun NoteChip(visible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.feature_incall_note_open)
    AnimatedVisibility(
        visible = visible,
        modifier = modifier.fillMaxWidth(),
        enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
        exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.colorOf(Backdrop.Overlay))
                    .pressable(onClick = onClick, pressedScale = PressScale.Button)
                    .defaultMinSize(minHeight = 40.dp)
                    .semantics { contentDescription = description }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(ParloIcons.PencilSimple, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.feature_incall_note_chip), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * The writing panel, laid over the stage between the caller's name and the end button: the
 * controls fade away behind it, and the end button stays reachable above the keyboard. What is
 * typed goes to [onNoteChange] as it is typed (the view model keeps it a moment later), so
 * nothing is lost if the call ends mid-sentence. [note] only seeds the field when the panel opens.
 */
@Composable
internal fun CallNotePanel(
    visible: Boolean,
    note: String,
    onNoteChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier.fillMaxSize(),
        enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard(), initialScale = 0.94f),
        exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.94f),
    ) {
        NoteSheet(note, onNoteChange, onDone)
    }
}

@Composable
private fun NoteSheet(note: String, onNoteChange: (String) -> Unit, onDone: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    val state = rememberTextFieldState(note)
    val change by rememberUpdatedState(onNoteChange)
    // Every edit goes up; the seed itself (the first emission) is not one.
    LaunchedEffect(state) {
        var first = true
        snapshotFlow { state.text.toString() }.collect {
            if (first) first = false else change(it)
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    val sheetShape = RoundedCornerShape(28.dp)
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(sheetShape)
            .background(colors.colorOf(Backdrop.Overlay))
            .shineEdge(sheetShape)
            .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                ParloIcons.PencilSimple,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                stringResource(R.string.feature_incall_note_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                modifier = Modifier.weight(1f).padding(start = 12.dp, end = 8.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ParloButton(
                text = stringResource(R.string.feature_incall_note_done),
                onClick = {
                    keyboard?.hide()
                    onDone()
                },
                icon = ParloIcons.Check,
                contentPadding = PaddingValues(start = 14.dp, end = 18.dp),
                backdrop = Backdrop.Overlay,
            )
        }
        val hint = stringResource(R.string.feature_incall_note_hint)
        val fieldShape = RoundedCornerShape(20.dp)
        androidx.compose.foundation.text.BasicTextField(
            state = state,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 12.dp, end = 8.dp)
                .focusRequester(focus)
                .semantics { contentDescription = hint },
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2),
            scrollState = rememberScrollState(),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            inputTransformation = { if (length > CallNotesRepository.MAX_LENGTH) revertAllChanges() },
            decorator = { inner ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(fieldShape)
                        .background(colors.raisedOn(Backdrop.Overlay))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    if (state.text.isEmpty()) {
                        Text(
                            hint,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    inner()
                }
            },
        )
        // What is typed is kept as it is typed; saying so means Done is not a save button.
        Row(
            Modifier.padding(top = 10.dp, start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                ParloIcons.CheckCircle,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                stringResource(R.string.feature_incall_note_autosave),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
