package io.github.alokdebnath.parlo.feature.contacts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_RADIUS
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloMenu
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.model.LabeledValue
import kotlinx.coroutines.flow.first

/** One UI's grouped editor card: a rounded surface holding a section's filled fields. */
@Composable
internal fun EditorCard(
    modifier: Modifier = Modifier,
    spacing: Dp = 0.dp,
    padding: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            // Rows added or removed ease the card (and what's below it) to its new height.
            .animateContentSize(ParloMotion.standard())
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/**
 * An editable list of labelled values (phones, emails…): each with a label picker and a remove
 * button, plus an "Add" button. Always keeps at least one empty field for the first value.
 */
@Composable
internal fun LabeledFieldList(
    kind: FieldKind,
    values: List<LabeledValue>,
    onChange: (List<LabeledValue>) -> Unit,
    placeholder: String,
    addLabel: String,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
) {
    EditorCard {
        FieldRows(values, onChange, LabeledValue("", kind.defaultType), addLabel) { value, onValue, remove ->
            ParloTextField(
                value = value.value,
                onValueChange = { text -> onValue(value.copy(value = text)) },
                hint = placeholder,
                clearDescription = stringResource(R.string.feature_contacts_clear),
                singleLine = singleLine,
                minLines = if (singleLine) 1 else 2,
                keyboardOptions = keyboard,
                container = Color.Transparent,
                modifier = Modifier.weight(1f),
            )
            LabelPicker(kind, value) { type, label -> onValue(value.copy(type = type, label = label)) }
            RemoveButton(remove)
        }
    }
}

/** A plain list of strings (websites) with add and remove. */
@Composable
internal fun StringFieldList(
    values: List<String>,
    onChange: (List<String>) -> Unit,
    placeholder: String,
    addLabel: String,
) {
    EditorCard {
        FieldRows(values, onChange, "", addLabel) { value, onValue, remove ->
            ParloTextField(
                value = value,
                onValueChange = onValue,
                hint = placeholder,
                clearDescription = stringResource(R.string.feature_contacts_clear),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                container = Color.Transparent,
                modifier = Modifier.weight(1f),
            )
            RemoveButton(remove)
        }
    }
}

@Composable
private fun RemoveButton(onClick: () -> Unit) {
    ParloIconButton(
        ParloIcons.MinusCircle,
        stringResource(R.string.feature_contacts_remove),
        onClick = onClick,
    )
}

/** One editable row with a stable identity, so removing another row never hands it that row's state. */
private class FieldRow<T>(val id: Long, initial: T, shown: Boolean) {
    var value by mutableStateOf(initial)
    var removed by mutableStateOf(false)
    val visibility = MutableTransitionState(shown).apply { targetState = true }
}

/** The rows a list shows, including ones still animating out. They start from the values given once. */
private class FieldRowList<T>(initial: List<T>) {
    private var nextId = 0L
    val rows = mutableStateListOf<FieldRow<T>>().apply { initial.forEach { add(FieldRow(nextId++, it, true)) } }

    fun add(value: T) {
        rows.add(FieldRow(nextId++, value, false))
    }

    fun live(): List<T> = rows.filter { !it.removed }.map { it.value }
}

/**
 * The rows of an editable list plus its "Add" button. Rows grow and fade in when added and
 * shrink and fade out when removed; the list tells [onChange] the remaining values at once.
 */
@Composable
private fun <T> ColumnScope.FieldRows(
    initial: List<T>,
    onChange: (List<T>) -> Unit,
    newValue: T,
    addLabel: String,
    row: @Composable RowScope.(value: T, onValue: (T) -> Unit, remove: () -> Unit) -> Unit,
) {
    val list = remember { FieldRowList(initial) }
    list.rows.toList().forEach { entry ->
        key(entry.id) {
            LaunchedEffect(entry.removed) {
                if (!entry.removed) return@LaunchedEffect
                entry.visibility.targetState = false
                snapshotFlow { entry.visibility.isIdle && !entry.visibility.currentState }.first { it }
                list.rows.remove(entry)
            }
            AnimatedVisibility(
                visibleState = entry.visibility,
                enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
                exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
            ) {
                Column {
                    // A line between entries, as rows in a card have, instead of a stack of pills.
                    if (entry !== list.rows.firstOrNull { !it.removed }) FieldDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        row(
                            entry.value,
                            { updated ->
                                entry.value = updated
                                onChange(list.live())
                            },
                            {
                                entry.removed = true
                                onChange(list.live())
                            },
                        )
                    }
                }
            }
        }
    }
    if (list.rows.any { !it.removed }) FieldDivider()
    ParloButton(
        text = addLabel,
        style = ButtonStyle.Text,
        icon = ParloIcons.Plus,
        onClick = {
            list.add(newValue)
            onChange(list.live())
        },
    )
}

@Composable
private fun LabelPicker(kind: FieldKind, value: LabeledValue, onPick: (Int, String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var askCustom by remember { mutableStateOf(false) }
    val field = rememberTextFieldState()
    Box {
        ParloButton(
            text = value.label(kind),
            style = ButtonStyle.Text,
            icon = ParloIcons.CaretDown,
            onClick = { open = true },
        )
        ParloMenu(
            expanded = open,
            onDismiss = { open = false },
            entries = kind.types.map { type ->
                val label = typeLabel(kind, type, null)
                MenuEntry(label, selected = value.label == null && value.type == type, onClick = {
                    onPick(type, null)
                })
            } + MenuEntry(
                stringResource(R.string.feature_contacts_custom_label),
                selected = value.label != null,
                onClick = {
                    // Start from the current label before the dialog's first frame.
                    field.setTextAndPlaceCursorAtEnd(value.label.orEmpty())
                    askCustom = true
                },
            ),
        )
    }
    ParloDialog(
        visible = askCustom,
        onDismiss = { askCustom = false },
        confirmLabel = stringResource(R.string.feature_contacts_ok),
        onConfirm = { onPick(kind.customType, field.text.toString().trim()) },
        confirmEnabled = field.text.isNotBlank(),
        title = stringResource(R.string.feature_contacts_custom_label),
    ) {
        ParloTextField(
            state = field,
            hint = stringResource(R.string.feature_contacts_custom_label),
            clearDescription = stringResource(R.string.feature_contacts_clear),
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
            backdrop = Backdrop.Overlay,
            autoFocus = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = {
                if (field.text.isNotBlank()) {
                    askCustom = false
                    onPick(kind.customType, field.text.toString().trim())
                }
            },
        )
    }
}

/** The line between fields in an editor card, inset to the fields' text. */
@Composable
internal fun FieldDivider() {
    RowDivider(start = FIELD_INSET, end = FIELD_INSET)
}

/** Where a field's text starts in its card. */
internal val FIELD_INSET = 20.dp
