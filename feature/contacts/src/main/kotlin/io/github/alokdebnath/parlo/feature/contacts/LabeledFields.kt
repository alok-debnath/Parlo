package io.github.alokdebnath.parlo.feature.contacts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.model.LabeledValue

/** One UI's grouped editor card: a rounded surface holding a section's filled fields. */
@Composable
internal fun EditorCard(
    modifier: Modifier = Modifier,
    spacing: Dp = 8.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(12.dp),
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
        values.forEachIndexed { index, value ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                ParloTextField(
                    value = value.value,
                    onValueChange = { text ->
                        onChange(
                            values.toMutableList().also {
                                it[index] =
                                    value.copy(value = text)
                            },
                        )
                    },
                    hint = placeholder,
                    clearDescription = stringResource(R.string.feature_contacts_clear),
                    singleLine = singleLine,
                    minLines = if (singleLine) 1 else 2,
                    keyboardOptions = keyboard,
                    modifier = Modifier.weight(1f),
                )
                LabelPicker(kind, value) { type, label ->
                    onChange(values.toMutableList().also { it[index] = value.copy(type = type, label = label) })
                }
                ParloIconButton(
                    Icons.Filled.RemoveCircleOutline,
                    stringResource(R.string.feature_contacts_remove),
                    onClick = { onChange(values.toMutableList().also { it.removeAt(index) }) },
                )
            }
        }
        ParloButton(
            text = addLabel,
            style = ButtonStyle.Text,
            icon = Icons.Filled.Add,
            onClick = { onChange(values + LabeledValue("", kind.defaultType)) },
        )
    }
}

@Composable
private fun LabelPicker(kind: FieldKind, value: LabeledValue, onPick: (Int, String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var askCustom by remember { mutableStateOf(false) }
    Box {
        ParloButton(
            text = value.label(kind),
            style = ButtonStyle.Text,
            icon = Icons.Filled.ArrowDropDown,
            onClick = { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            kind.types.forEach { type ->
                DropdownMenuItem(text = { Text(typeLabel(kind, type, null)) }, onClick = {
                    open = false
                    onPick(type, null)
                })
            }
            DropdownMenuItem(text = { Text(stringResource(R.string.feature_contacts_custom_label)) }, onClick = {
                open = false
                askCustom = true
            })
        }
    }
    var text by remember { mutableStateOf("") }
    LaunchedEffect(askCustom) { if (askCustom) text = value.label.orEmpty() }
    ParloDialog(
        visible = askCustom,
        onDismiss = { askCustom = false },
        confirmLabel = stringResource(R.string.feature_contacts_ok),
        onConfirm = { onPick(kind.customType, text.trim()) },
        confirmEnabled = text.isNotBlank(),
        dismissLabel = stringResource(R.string.feature_contacts_cancel),
        title = stringResource(R.string.feature_contacts_custom_label),
    ) {
        ParloTextField(
            value = text,
            onValueChange = { text = it },
            hint = stringResource(R.string.feature_contacts_custom_label),
            clearDescription = stringResource(R.string.feature_contacts_clear),
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            autoFocus = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = {
                if (text.isNotBlank()) {
                    askCustom = false
                    onPick(kind.customType, text.trim())
                }
            },
        )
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
        values.forEachIndexed { index, value ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                ParloTextField(
                    value = value,
                    onValueChange = { text -> onChange(values.toMutableList().also { it[index] = text }) },
                    hint = placeholder,
                    clearDescription = stringResource(R.string.feature_contacts_clear),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.weight(1f),
                )
                ParloIconButton(
                    Icons.Filled.RemoveCircleOutline,
                    stringResource(R.string.feature_contacts_remove),
                    onClick = { onChange(values.toMutableList().also { it.removeAt(index) }) },
                )
            }
        }
        ParloButton(
            text = addLabel,
            style = ButtonStyle.Text,
            icon = Icons.Filled.Add,
            onClick = { onChange(values + "") },
        )
    }
}
