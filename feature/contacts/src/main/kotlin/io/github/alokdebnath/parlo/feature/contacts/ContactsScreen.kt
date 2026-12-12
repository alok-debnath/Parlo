package io.github.alokdebnath.parlo.feature.contacts

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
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
    val itemKeys = remember { mutableListOf<Any>() }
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
            ContactsList(state, viewModel, navigator, listState, itemKeys, menu = {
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
                    val index = itemKeys.indexOf(letterKey(letter))
                    if (index >= 0) scope.launch { listState.scrollToItem(index + HEADER_ITEMS) }
                },
                modifier = Modifier.align(Alignment.CenterEnd).padding(
                    top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 112.dp,
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp,
                ),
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

/** Items the large header adds to the lazy list before the first one declared here. */
private const val HEADER_ITEMS = 1

private fun letterKey(letter: String) = "letter-$letter"

/** Adds an item and records its key, so jumps to a section follow the real order of the list. */
private fun LazyListScope.keyedItem(
    keys: MutableList<Any>,
    key: Any,
    contentType: Any? = null,
    content: @Composable LazyItemScope.() -> Unit,
) {
    keys += key
    item(key = key, contentType = contentType, content = content)
}

@Composable
private fun ContactsList(
    state: ContactsUiState,
    viewModel: ContactsViewModel,
    navigator: ContactsNavigator,
    listState: LazyListState,
    itemKeys: MutableList<Any>,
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
        itemKeys.clear()
        if (state.favourites.isNotEmpty()) {
            keyedItem(itemKeys, "favourites-header", contentType = "header") {
                FavouritesHeader(Modifier.animateItem())
            }
            keyedItem(itemKeys, "favourites", contentType = "favourites") {
                FavouritesRow(
                    favourites = state.favourites,
                    displayName = name,
                    selecting = state.selecting,
                    selected = state.selected,
                    onClick = open,
                    onLongClick = { viewModel.toggleSelected(it.id) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        keyedItem(itemKeys, "profile-header", contentType = "header") {
            SectionHeader(stringResource(R.string.feature_contacts_my_profile), Modifier.animateItem())
        }
        keyedItem(itemKeys, "profile", contentType = "profile") {
            val profile = state.profile
            Box(Modifier.groupedItem(0, 1).animateItem()) {
                ParloRow(
                    title = profile?.name ?: stringResource(R.string.feature_contacts_set_up_profile),
                    onClick = {
                        if (profile != null) {
                            navigator.openContact(profile.id)
                        } else {
                            navigator.editContact(ContactEditKey(profile = true))
                        }
                    },
                    leading = { Avatar(name = profile?.name, photoUri = profile?.photoUri, size = 48.dp) },
                )
            }
        }
        if (state.sections.isEmpty() && !state.loading) {
            keyedItem(itemKeys, "empty") {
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
            keyedItem(itemKeys, letterKey(section.letter), contentType = "letter") {
                SectionHeader(section.letter, Modifier.animateItem())
            }
            section.contacts.forEachIndexed { index, contact ->
                keyedItem(itemKeys, contact.id, contentType = "contact") {
                    Column(Modifier.groupedItem(index, section.contacts.size).animateItem()) {
                        ContactRow(
                            contact = contact,
                            displayName = name(contact),
                            selecting = state.selecting,
                            selected = contact.id in state.selected,
                            onClick = { open(contact) },
                            onLongClick = { viewModel.toggleSelected(contact.id) },
                        )
                        if (index < section.contacts.size - 1) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = ContactNameStart, end = ParloSpacing.rowInset),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The Favourites caption with a small grey star before it, as One UI. */
@Composable
private fun FavouritesHeader(modifier: Modifier = Modifier) {
    Box(modifier) {
        SectionHeader(
            stringResource(R.string.feature_contacts_favourites),
            Modifier.padding(start = STAR_SIZE + 4.dp),
        )
        Icon(
            Icons.Filled.Star,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(start = ParloSpacing.textStart, top = 16.dp, bottom = 8.dp)
                .size(STAR_SIZE)
                .align(Alignment.CenterStart),
        )
    }
}

private val STAR_SIZE = 14.dp

@Composable
private fun ContactsMenu(
    onGroups: () -> Unit,
    onTrash: () -> Unit,
    onDuplicates: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onSettings: () -> Unit,
) {
    MoreMenuButton(
        contentDescription = stringResource(R.string.feature_contacts_more),
        entries = listOf(
            MenuEntry(stringResource(R.string.feature_contacts_groups), onClick = onGroups),
            MenuEntry(stringResource(R.string.feature_contacts_duplicates), onClick = onDuplicates),
            MenuEntry(stringResource(R.string.feature_contacts_import), onClick = onImport),
            MenuEntry(stringResource(R.string.feature_contacts_export), onClick = onExport),
            MenuEntry(stringResource(R.string.feature_contacts_trash), onClick = onTrash),
            MenuEntry(stringResource(R.string.feature_contacts_settings), onClick = onSettings),
        ),
    )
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
