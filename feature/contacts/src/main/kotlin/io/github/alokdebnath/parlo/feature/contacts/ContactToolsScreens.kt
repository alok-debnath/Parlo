package io.github.alokdebnath.parlo.feature.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.model.DuplicateReason
import java.util.concurrent.TimeUnit

@Composable
private fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.feature_contacts_back))
    }
}

@Composable
fun ContactGroupsScreen(navigator: ContactsNavigator, viewModel: ContactGroupsViewModel = hiltViewModel()) {
    val groups by viewModel.groupList.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    LargeHeaderList(
        title = stringResource(R.string.feature_contacts_groups),
        navigationIcon = { BackButton(navigator::back) },
        actions = {
            IconButton(onClick = { creating = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.feature_contacts_new_group))
            }
        },
    ) {
        val list = groups ?: return@LargeHeaderList
        if (list.isEmpty()) {
            item {
                EmptyState(
                    Icons.Filled.Group,
                    stringResource(R.string.feature_contacts_no_groups),
                    "",
                    Modifier.padding(top = 32.dp),
                )
            }
        }
        list.forEachIndexed { index, group ->
            item(key = group.id) {
                Box(Modifier.groupedItem(index, list.size)) {
                    ParloRow(
                        title = group.title,
                        subtitle = pluralStringResource(
                            R.plurals.feature_contacts_members,
                            group.memberCount,
                            group.memberCount,
                        ),
                        onClick = { navigator.openGroup(group.id, group.title) },
                        leading = { Icon(Icons.Filled.Group, contentDescription = null) },
                    )
                }
            }
        }
    }
    if (creating) {
        TextPrompt(
            title = stringResource(R.string.feature_contacts_new_group),
            initial = "",
            confirm = stringResource(R.string.feature_contacts_create),
            onConfirm = viewModel::create,
            onDismiss = { creating = false },
        )
    }
}

@Composable
fun ContactGroupScreen(
    groupId: Long,
    title: String,
    navigator: ContactsNavigator,
    viewModel: ContactGroupViewModel =
        hiltViewModel<ContactGroupViewModel, ContactGroupViewModel.Factory>(key = "group-$groupId") {
            it.create(groupId)
        },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var renaming by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var shownTitle by rememberSaveable { mutableStateOf(title) }

    LargeHeaderList(
        title = shownTitle,
        subtitle = pluralStringResource(R.plurals.feature_contacts_members, state.members.size, state.members.size),
        navigationIcon = { BackButton(navigator::back) },
        actions = {
            IconButton(onClick = { picking = true }) {
                Icon(Icons.Filled.PersonAdd, contentDescription = stringResource(R.string.feature_contacts_add_members))
            }
            IconButton(onClick = { renaming = true }) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.feature_contacts_rename_group))
            }
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.feature_contacts_delete_group))
            }
        },
    ) {
        if (state.members.isEmpty()) {
            item {
                EmptyState(
                    Icons.Filled.Group,
                    stringResource(R.string.feature_contacts_no_members),
                    "",
                    Modifier.padding(top = 32.dp),
                )
            }
        }
        state.members.forEachIndexed { index, contact ->
            item(key = contact.id) {
                Box(Modifier.groupedItem(index, state.members.size)) {
                    ContactRow(contact, contact.name, selecting = false, selected = false, onClick = {
                        navigator.openContact(contact.id)
                    }, onLongClick = {})
                }
            }
        }
    }

    if (renaming) {
        TextPrompt(
            stringResource(
                R.string.feature_contacts_rename_group,
            ),
            shownTitle,
            stringResource(R.string.feature_contacts_ok),
            onConfirm = {
                shownTitle = it
                viewModel.rename(it)
            },
            onDismiss = { renaming = false },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.feature_contacts_delete_group)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete(navigator::back)
                }) { Text(stringResource(R.string.feature_contacts_delete)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmDelete = false
                }) { Text(stringResource(R.string.feature_contacts_cancel)) }
            },
        )
    }
    if (picking) {
        var chosen by remember { mutableStateOf(state.members.map { it.id }.toSet()) }
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(R.string.feature_contacts_add_members)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(state.everyone, key = { it.id }) { contact ->
                        val checked = contact.id in chosen
                        Row(
                            modifier = Modifier.fillMaxWidth().toggleable(
                                value = checked,
                                role = Role.Checkbox,
                                interactionSource = null,
                                indication = null,
                                onValueChange = { on -> chosen = if (on) chosen + contact.id else chosen - contact.id },
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Text(contact.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    picking = false
                    viewModel.setMembers(chosen)
                }) { Text(stringResource(R.string.feature_contacts_done)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(stringResource(R.string.feature_contacts_cancel)) }
            },
        )
    }
}

@Composable
fun ContactTrashScreen(navigator: ContactsNavigator, viewModel: ContactTrashViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    LargeHeaderList(
        title = stringResource(R.string.feature_contacts_trash),
        subtitle = stringResource(R.string.feature_contacts_trash_explain),
        navigationIcon = { BackButton(navigator::back) },
        actions = {
            if (!items.isNullOrEmpty()) {
                IconButton(onClick = viewModel::emptyTrash) {
                    Icon(
                        Icons.Filled.DeleteSweep,
                        contentDescription = stringResource(R.string.feature_contacts_empty_trash),
                    )
                }
            }
        },
    ) {
        val list = items ?: return@LargeHeaderList
        if (list.isEmpty()) {
            item {
                EmptyState(
                    Icons.Filled.Delete,
                    stringResource(R.string.feature_contacts_trash_empty),
                    "",
                    Modifier.padding(top = 32.dp),
                )
            }
        }
        list.forEachIndexed { index, contact ->
            item(key = contact.id) {
                val daysLeft = (
                    30 - TimeUnit.MILLISECONDS.toDays(
                        System.currentTimeMillis() - contact.deletedAtMillis,
                    )
                    ).toInt().coerceAtLeast(0)
                Column(Modifier.groupedItem(index, list.size)) {
                    ParloRow(
                        title = contact.name,
                        subtitle = pluralStringResource(R.plurals.feature_contacts_days_left, daysLeft, daysLeft),
                        leading = { Avatar(name = contact.name) },
                        trailing = {
                            TextButton(onClick = {
                                viewModel.restore(contact.id)
                            }) { Text(stringResource(R.string.feature_contacts_restore)) }
                            IconButton(onClick = { viewModel.deleteForever(contact.id) }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = stringResource(R.string.feature_contacts_delete_forever),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun ContactDuplicatesScreen(navigator: ContactsNavigator, viewModel: ContactDuplicatesViewModel = hiltViewModel()) {
    val sets by viewModel.sets.collectAsStateWithLifecycle()
    LargeHeaderList(
        title = stringResource(R.string.feature_contacts_duplicates),
        navigationIcon = { BackButton(navigator::back) },
        actions = {
            if (!sets.isNullOrEmpty()) {
                TextButton(onClick = viewModel::mergeAll) { Text(stringResource(R.string.feature_contacts_merge_all)) }
            }
        },
    ) {
        val list = sets ?: return@LargeHeaderList
        if (list.isEmpty()) {
            item {
                EmptyState(
                    Icons.Filled.MergeType,
                    stringResource(R.string.feature_contacts_no_duplicates),
                    "",
                    Modifier.padding(top = 32.dp),
                )
            }
        }
        list.forEachIndexed { setIndex, set ->
            item(key = "set-$setIndex") {
                SectionHeader(
                    stringResource(
                        if (set.reason ==
                            DuplicateReason.SameName
                        ) {
                            R.string.feature_contacts_same_name
                        } else {
                            R.string.feature_contacts_same_number
                        },
                    ),
                )
                Column(Modifier.groupedItem(0, 1)) {
                    set.contacts.forEachIndexed { index, contact ->
                        ParloRow(title = contact.name, leading = {
                            Avatar(name = contact.name, photoUri = contact.photoUri)
                        })
                        if (index <
                            set.contacts.size - 1
                        ) {
                            HorizontalDivider(
                                Modifier.padding(start = 76.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = {
                            viewModel.merge(set)
                        }) { Text(stringResource(R.string.feature_contacts_merge)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextPrompt(
    title: String,
    initial: String,
    confirm: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = text, onValueChange = {
                text = it
            }, singleLine = true, placeholder = { Text(stringResource(R.string.feature_contacts_group_name)) })
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = {
                onConfirm(text.trim())
                onDismiss()
            }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_contacts_cancel)) } },
    )
}
