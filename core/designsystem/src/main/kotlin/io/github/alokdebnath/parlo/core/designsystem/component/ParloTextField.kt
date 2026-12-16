package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn

/**
 * One UI's text field: a 52dp pill on a soft grey fill. The hint fades out as you type and a
 * clear button scales in. [clearDescription] is the clear button's TalkBack label.
 *
 * [label] shows a small caption above the field (for forms where the hint is not enough).
 * With [singleLine] off the field grows from [minLines] and takes 20dp corners instead of a
 * pill, with no clear button. The fill is the raised colour for [backdrop] (pass
 * [Backdrop.Overlay] inside a dialog or sheet); [container] overrides it, for example
 * [Color.Transparent] for a field drawn as a card row. [autoFocus] focuses the field and shows
 * the keyboard when it enters the composition.
 */
@Composable
fun ParloTextField(
    state: TextFieldState,
    hint: String,
    clearDescription: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = Int.MAX_VALUE,
    backdrop: Backdrop = Backdrop.Card,
    container: Color = Color.Unspecified,
    autoFocus: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
) {
    val colors = MaterialTheme.colorScheme
    val fill = container.takeOrElse { colors.raisedOn(backdrop) }
    // The clear button's cross is cut out of its disc in whatever lies under the field.
    val cutOut = if (fill.alpha < 1f) colors.colorOf(backdrop) else fill
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    if (autoFocus) {
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    Column(modifier.fillMaxWidth().keyboardDismissTarget()) {
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, bottom = 6.dp).clearAndSetSemantics {},
            )
        }
        // The clear button shows only while typing in this field, as on One UI and iOS: a form
        // of filled fields stays calm instead of a column of crosses.
        var focused by remember { mutableStateOf(false) }
        BasicTextField(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .semantics {
                    contentDescription = if (label != null) "$label, $hint" else hint
                    // TalkBack can clear the field without focusing it first, though the button
                    // only shows while typing.
                    if (singleLine && state.text.isNotEmpty()) {
                        customActions = listOf(
                            CustomAccessibilityAction(clearDescription) {
                                state.clearText()
                                true
                            },
                        )
                    }
                },
            lineLimits = if (singleLine) {
                TextFieldLineLimits.SingleLine
            } else {
                TextFieldLineLimits.MultiLine(minHeightInLines = minLines, maxHeightInLines = maxLines)
            },
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            decorator = { inner ->
                val shape = if (singleLine) CircleShape else RoundedCornerShape(20.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(shape)
                        .background(fill)
                        .padding(start = 20.dp, end = if (singleLine) 4.dp else 20.dp),
                    verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                ) {
                    Box(
                        Modifier.weight(1f).padding(vertical = if (singleLine) 0.dp else 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        val hintAlpha by animateFloatAsState(
                            if (state.text.isEmpty()) 1f else 0f,
                            ParloMotion.standard(),
                            label = "hint",
                        )
                        Text(
                            hint,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
                            color = colors.onSurfaceVariant,
                            // A long hint wraps in a multi-line field instead of being cut off.
                            maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                            overflow = TextOverflow.Ellipsis,
                            // The field carries the label, so TalkBack skips the placeholder.
                            modifier = Modifier.graphicsLayer { alpha = hintAlpha }.clearAndSetSemantics {},
                        )
                        inner()
                    }
                    if (singleLine) {
                        AnimatedVisibility(
                            visible = focused && state.text.isNotEmpty(),
                            enter = fadeIn(ParloMotion.standard()) +
                                scaleIn(ParloMotion.bouncy(), initialScale = 0.6f),
                            exit = fadeOut(ParloMotion.standard()) +
                                scaleOut(ParloMotion.standard(), targetScale = 0.6f),
                        ) {
                            Box(
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .pressable(
                                        onClick = { state.clearText() },
                                        pressedScale = PressScale.Icon,
                                        highlight = true,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                // A small filled disc with a cross cut out of it.
                                Box(
                                    Modifier
                                        .size(20.dp)
                                        .background(colors.onSurfaceVariant.copy(alpha = 0.7f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        ParloIcons.X,
                                        contentDescription = clearDescription,
                                        modifier = Modifier.size(12.dp),
                                        tint = cutOut,
                                    )
                                }
                            }
                        }
                    }
                }
            },
        )
    }
}

/**
 * For draft forms. [value] can refresh until the first edit. After that, only the editor writes
 * text. Use the state overload for fields with explicit resets or external replacements.
 */
@Composable
fun ParloTextField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    clearDescription: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = Int.MAX_VALUE,
    backdrop: Backdrop = Backdrop.Card,
    container: Color = Color.Unspecified,
    autoFocus: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
) {
    val state = rememberTextFieldState(value)
    val latest by rememberUpdatedState(onValueChange)
    val current by rememberUpdatedState(value)
    LaunchedEffect(state) {
        state.bindDraft({ current }) { latest(it) }
    }
    ParloTextField(
        state = state,
        hint = hint,
        clearDescription = clearDescription,
        modifier = modifier,
        label = label,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        backdrop = backdrop,
        container = container,
        autoFocus = autoFocus,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
    )
}

internal suspend fun TextFieldState.bindDraft(modelText: () -> String, onEdit: (String) -> Unit) {
    var previous = modelText()
    var edited = false
    snapshotFlow { text.toString() to modelText() }.collect { (text, model) ->
        if (text != previous) {
            edited = true
            previous = text
            onEdit(text)
        } else if (!edited && model != previous) {
            previous = model
            setTextAndPlaceCursorAtEnd(model)
        }
    }
}
