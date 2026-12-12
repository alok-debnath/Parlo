package io.github.alokdebnath.parlo.feature.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.model.LabeledValue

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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEachIndexed { index, value ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = value.value,
                    onValueChange = { text ->
                        onChange(
                            values.toMutableList().also {
                                it[index] =
                                    value.copy(value = text)
                            },
                        )
                    },
                    placeholder = { Text(placeholder) },
                    singleLine = singleLine,
                    keyboardOptions = keyboard,
                    shape = MaterialTheme.shapes.medium,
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
    if (askCustom) {
        var text by remember { mutableStateOf(value.label.orEmpty()) }
        AlertDialog(
            onDismissRequest = { askCustom = false },
            title = { Text(stringResource(R.string.feature_contacts_custom_label)) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = {
                ParloButton(
                    text = stringResource(R.string.feature_contacts_ok),
                    style = ButtonStyle.Text,
                    enabled = text.isNotBlank(),
                    onClick = {
                        askCustom = false
                        onPick(kind.customType, text.trim())
                    },
                )
            },
            dismissButton = {
                ParloButton(
                    text = stringResource(R.string.feature_contacts_cancel),
                    style = ButtonStyle.Text,
                    onClick = { askCustom = false },
                )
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEachIndexed { index, value ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { text -> onChange(values.toMutableList().also { it[index] = text }) },
                    placeholder = { Text(placeholder) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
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
