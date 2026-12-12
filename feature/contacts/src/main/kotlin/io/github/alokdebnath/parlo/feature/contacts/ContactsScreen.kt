package io.github.alokdebnath.parlo.feature.contacts

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactSummary
import kotlinx.coroutines.launch

@Composable
fun ContactsScreen(
    navigator: ContactsNavigator,
    modifier: Modifier = Modifier,
    viewModel: ContactsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<android.net.Uri?>(null) }
    var accounts by remember { mutableStateOf<List<ContactAccount>>(emptyList()) }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermission()
        onPauseOrDispose {}
    }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refreshPermission()
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                accounts = viewModel.writableAccounts()
                if (accounts.size <= 1) {
                    val count = viewModel.import(uri, null)
                    Toast.makeText(
                        context,
                        resources.getQuantityString(R.plurals.feature_contacts_imported, count, count),
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    pendingImport = uri
                }
            }
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { uri ->
        if (uri != null) {
            scope.launch {
                val count = viewModel.export(uri)
                viewModel.clearSelection()
                Toast.makeText(
                    context,
                    resources.getQuantityString(R.plurals.feature_contacts_exported, count, count),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    Box(modifier.fillMaxSize()) {
        if (!state.hasPermission) {
            EmptyState(
                icon = Icons.Filled.Contacts,
                title = stringResource(R.string.feature_contacts_permission_title),
                message = stringResource(R.string.feature_contacts_permission_message),
                action = {
                    Button(onClick = {
                        permissionRequest.launch(
                            arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS),
                        )
                    }) { Text(stringResource(R.string.feature_contacts_permission_action)) }
                },
            )
        } else {
            ContactsList(state, viewModel, navigator, listState, menu = {
                ContactsMenu(
                    onGroups = navigator::openGroups,
                    onTrash = navigator::openTrash,
                    onDuplicates = navigator::openDuplicates,
                    onImport = { importer.launch(arrayOf("text/x-vcard", "text/vcard", "text/directory", "*/*")) },
                    onExport = { exporter.launch("contacts.vcf") },
                    onSettings = navigator::openSettings,
                )
            })
            IndexScroller(
                letters = state.sections.map { it.letter },
                onLetter = { letter ->
                    val index = listIndexOf(state, letter)
                    if (index >= 0) scope.launch { listState.scrollToItem(index) }
                },
                modifier = Modifier.align(Alignment.CenterEnd).padding(top = 160.dp, bottom = 120.dp),
            )
        }

        if (state.selecting) {
            SelectionBars(
                count = state.selected.size,
                onCancel = viewModel::clearSelection,
                onDelete = { confirmDelete = true },
                onShare = { exporter.launch("contacts.vcf") },
            )
        }
        if (state.searching) {
            SearchBar(state.query, viewModel::setQuery, onClose = { viewModel.setSearching(false) })
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = {
                Text(
                    pluralStringResource(
                        R.plurals.feature_contacts_delete_confirm,
                        state.selected.size,
                        state.selected.size,
                    ),
                )
            },
            text = { Text(stringResource(R.string.feature_contacts_delete_explain)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.deleteSelected()
                }) { Text(stringResource(R.string.feature_contacts_delete)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmDelete = false
                }) { Text(stringResource(R.string.feature_contacts_cancel)) }
            },
        )
    }
    pendingImport?.let { uri ->
        AccountPickerSheet(
            accounts = accounts,
            onPick = { account ->
                pendingImport = null
                scope.launch {
                    val count = viewModel.import(uri, account.takeUnless { it.isDevice })
                    Toast.makeText(
                        context,
                        resources.getQuantityString(R.plurals.feature_contacts_imported, count, count),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onDismiss = { pendingImport = null },
        )
    }
}

/** Index of the first contact of [letter] in the lazy list, counting the header items before it. */
private fun listIndexOf(state: ContactsUiState, letter: String): Int {
    var index = 1 // the large header
    index += 1 // profile card
    if (state.favourites.isNotEmpty()) index += 1 + state.favourites.size
    for (section in state.sections) {
        if (section.letter == letter) return index
        index += 1 + section.contacts.size
    }
    return -1
}

@Composable
private fun ContactsList(
    state: ContactsUiState,
    viewModel: ContactsViewModel,
    navigator: ContactsNavigator,
    listState: androidx.compose.foundation.lazy.LazyListState,
    menu: @Composable () -> Unit,
) {
    val name: (ContactSummary) -> String = { if (state.settings.familyNameFirst) it.nameAlternative else it.name }
    val open: (ContactSummary) -> Unit = { contact ->
        if (state.selecting) viewModel.toggleSelected(contact.id) else navigator.openContact(contact.id)
    }
    LargeHeaderList(
        title = stringResource(R.string.feature_contacts_title),
        subtitle = pluralStringResource(R.plurals.feature_contacts_count, state.total, state.total),
        state = listState,
        actions = {
            IconButton(onClick = { navigator.editContact(ContactEditKey()) }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.feature_contacts_add))
            }
            IconButton(onClick = { viewModel.setSearching(true) }) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.feature_contacts_search))
            }
            menu()
        },
    ) {
        item(key = "profile", contentType = "profile") {
            val profile = state.profile
            Box(Modifier.groupedItem(0, 1)) {
                ParloRow(
                    title = profile?.name ?: stringResource(R.string.feature_contacts_set_up_profile),
                    subtitle = stringResource(R.string.feature_contacts_my_profile),
                    onClick = {
                        if (profile !=
                            null
                        ) {
                            navigator.openContact(profile.id)
                        } else {
                            navigator.editContact(ContactEditKey(profile = true))
                        }
                    },
                    leading = {
                        io.github.alokdebnath.parlo.core.designsystem.component.Avatar(
                            name = profile?.name,
                            photoUri = profile?.photoUri,
                            size = 56.dp,
                        )
                    },
                )
            }
        }
        if (state.favourites.isNotEmpty()) {
            item(key = "favourites-header") { SectionHeader(stringResource(R.string.feature_contacts_favourites)) }
            state.favourites.forEachIndexed { index, contact ->
                item(key = "fav-${contact.id}", contentType = "contact") {
                    ContactRow(
                        contact = contact,
                        displayName = name(contact),
                        selecting = state.selecting,
                        selected = contact.id in state.selected,
                        onClick = { open(contact) },
                        onLongClick = { viewModel.toggleSelected(contact.id) },
                        modifier = Modifier.groupedItem(index, state.favourites.size),
                    )
                }
            }
        }
        if (state.sections.isEmpty() && !state.loading) {
            item(key = "empty") {
                EmptyState(
                    icon = Icons.Filled.Contacts,
                    title = stringResource(
                        if (state.total ==
                            0
                        ) {
                            R.string.feature_contacts_empty_title
                        } else {
                            R.string.feature_contacts_no_matches
                        },
                    ),
                    message = if (state.total == 0) stringResource(R.string.feature_contacts_empty_message) else "",
                    modifier = Modifier.padding(top = 32.dp),
                )
            }
        }
        state.sections.forEach { section ->
            item(key = "letter-${section.letter}", contentType = "letter") { SectionHeader(section.letter) }
            section.contacts.forEachIndexed { index, contact ->
                item(key = contact.id, contentType = "contact") {
                    Box(Modifier.groupedItem(index, section.contacts.size)) {
                        ContactRow(
                            contact = contact,
                            displayName = name(contact),
                            selecting = state.selecting,
                            selected = contact.id in state.selected,
                            onClick = { open(contact) },
                            onLongClick = { viewModel.toggleSelected(contact.id) },
                        )
                    }
                    if (index < section.contacts.size - 1) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 76.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactsMenu(
    onGroups: () -> Unit,
    onTrash: () -> Unit,
    onDuplicates: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onSettings: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.feature_contacts_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(
                R.string.feature_contacts_groups to onGroups,
                R.string.feature_contacts_duplicates to onDuplicates,
                R.string.feature_contacts_import to onImport,
                R.string.feature_contacts_export to onExport,
                R.string.feature_contacts_trash to onTrash,
                R.string.feature_contacts_settings to onSettings,
            ).forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        open = false
                        action()
                    },
                )
            }
        }
    }
}

@Composable
private fun SelectionBars(count: Int, onCancel: () -> Unit, onDelete: () -> Unit, onShare: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    pluralStringResource(R.plurals.feature_contacts_selected, count, count),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancel) { Text(stringResource(R.string.feature_contacts_cancel)) }
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
            Row(
                Modifier.navigationBarsPadding().padding(vertical = 8.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
            ) {
                TextButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Text(stringResource(R.string.feature_contacts_share), modifier = Modifier.padding(start = 8.dp))
                }
                TextButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Text(stringResource(R.string.feature_contacts_delete), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun SearchBar(query: String, onQueryChange: (String) -> Unit, onClose: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.feature_contacts_close),
                )
            }
            TextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(R.string.feature_contacts_search_hint)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountPickerSheet(
    accounts: List<ContactAccount>,
    onPick: (ContactAccount) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SectionHeader(stringResource(R.string.feature_contacts_save_to))
        accounts.forEach { account ->
            ParloRow(
                title = if (account.isDevice) stringResource(R.string.feature_contacts_device) else account.label,
                subtitle = account.type,
                onClick = { onPick(account) },
            )
        }
        Box(Modifier.navigationBarsPadding().padding(bottom = 16.dp))
    }
}
