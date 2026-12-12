package io.github.alokdebnath.parlo.feature.contacts

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyPage
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloSheet
import io.github.alokdebnath.parlo.core.designsystem.component.SearchableActions
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.SelectionAction
import io.github.alokdebnath.parlo.core.designsystem.component.SelectionBars
import io.github.alokdebnath.parlo.core.designsystem.component.SwipeAction
import io.github.alokdebnath.parlo.core.designsystem.component.SwipeActionsRow
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.rememberLastNonNull
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.component.skeletonCard
import io.github.alokdebnath.parlo.core.designsystem.component.stickySection
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import kotlinx.coroutines.launch

@Composable
fun ContactsScreen(
    navigator: ContactsNavigator,
    modifier: Modifier = Modifier,
    viewModel: ContactsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val messenger = rememberMessenger()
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
                    messenger.show(resources.getQuantityString(R.plurals.feature_contacts_imported, count, count))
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
                messenger.show(resources.getQuantityString(R.plurals.feature_contacts_exported, count, count))
            }
        }
    }

    Box(modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state.hasPermission,
            transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
            modifier = Modifier.fillMaxSize(),
            label = "permission or list",
        ) { granted ->
            if (!granted) {
                EmptyPage(
                    title = stringResource(R.string.feature_contacts_title),
                    icon = Icons.Filled.Contacts,
                    heading = stringResource(R.string.feature_contacts_permission_title),
                    message = stringResource(R.string.feature_contacts_permission_message),
                    action = {
                        ParloButton(
                            text = stringResource(R.string.feature_contacts_permission_action),
                            onClick = {
                                permissionRequest.launch(
                                    arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS),
                                )
                            },
                        )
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
        }

        val count = state.selected.size
        // The title keeps the last count while the bar slides away, instead of flashing "0 selected".
        var lastCount by remember { mutableIntStateOf(0) }
        LaunchedEffect(count) { if (count > 0) lastCount = count }
        val shownCount = if (count > 0) count else lastCount
        SelectionBars(
            visible = state.selecting,
            title = pluralStringResource(R.plurals.feature_contacts_selected, shownCount, shownCount),
            allSelected = state.selecting && count == state.sections.sumOf { it.contacts.size },
            onToggleAll = viewModel::toggleAll,
            onCancel = viewModel::clearSelection,
            actions = listOf(
                SelectionAction(
                    Icons.Filled.Share,
                    stringResource(R.string.feature_contacts_share),
                    { exporter.launch("contacts.vcf") },
                ),
                SelectionAction(
                    Icons.Filled.Delete,
                    stringResource(R.string.feature_contacts_delete),
                    { confirmDelete = true },
                    color = MaterialTheme.colorScheme.error,
                ),
            ),
        )
    }

    run {
        val undoLabel = stringResource(R.string.feature_contacts_undo)
        val deleteFailed = stringResource(R.string.feature_contacts_delete_failed)
        // Confirming clears the selection; keep the count the dialog opened with.
        val count = rememberLastNonNull(state.selected.size.takeIf { it > 0 }) ?: 1
        ParloDialog(
            visible = confirmDelete,
            onDismiss = { confirmDelete = false },
            confirmLabel = stringResource(R.string.feature_contacts_delete),
            onConfirm = {
                viewModel.deleteSelected(
                    onDeleted = { deleted, undo ->
                        messenger.show(
                            resources.getQuantityString(R.plurals.feature_contacts_deleted, deleted, deleted),
                            undoLabel,
                            undo,
                        )
                    },
                    onFailed = { messenger.show(deleteFailed) },
                )
            },
            dismissLabel = stringResource(R.string.feature_contacts_cancel),
            title = pluralStringResource(R.plurals.feature_contacts_delete_confirm, count, count),
            text = stringResource(R.string.feature_contacts_delete_explain),
            destructive = true,
        )
    }
    pendingImport?.let { uri ->
        AccountPickerSheet(
            accounts = accounts,
            onPick = { account ->
                pendingImport = null
                scope.launch {
                    val count = viewModel.import(uri, account.takeUnless { it.isDevice })
                    messenger.show(resources.getQuantityString(R.plurals.feature_contacts_imported, count, count))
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
    val context = LocalContext.current
    val familyNameFirst = state.settings.familyNameFirst
    val name: (ContactSummary) -> String = remember(familyNameFirst) {
        { if (familyNameFirst) it.nameAlternative else it.name }
    }
    val openContact = remember(navigator) { navigator::openContact }
    val onClick = remember(viewModel, openContact) { { id: Long -> viewModel.onContactClick(id, openContact) } }
    val onLongClick = remember(viewModel) { { id: Long -> viewModel.toggleSelected(id) } }
    val onCall = remember(viewModel) { { number: String -> viewModel.call(number) } }
    val onMessage = remember(context) { { number: String -> ExternalActions.message(context, number) } }
    val callLabel = stringResource(R.string.feature_contacts_call)
    val messageLabel = stringResource(R.string.feature_contacts_message)
    val accent = MaterialTheme.colorScheme.primary
    // Locals, so the rows below capture these and not the whole state.
    val selecting = state.selecting
    val selected = state.selected
    val numbers = state.numbers
    LargeHeaderList(
        title = stringResource(R.string.feature_contacts_title),
        // No count until the contacts are read, so it never flashes "0 contacts".
        subtitle = if (state.loading) {
            null
        } else {
            pluralStringResource(
                R.plurals.feature_contacts_count,
                state.total,
                state.total,
            )
        },
        state = listState,
        actions = {
            SearchableActions(
                searching = state.searching,
                query = state.query,
                onQueryChange = viewModel::setQuery,
                onClose = { viewModel.setSearching(false) },
                hint = stringResource(R.string.feature_contacts_search_hint),
                closeLabel = stringResource(R.string.feature_contacts_close),
            ) {
                ParloIconButton(
                    Icons.Filled.Add,
                    stringResource(R.string.feature_contacts_add),
                    onClick = { navigator.editContact(ContactEditKey()) },
                )
                ParloIconButton(
                    Icons.Filled.Search,
                    stringResource(R.string.feature_contacts_search),
                    onClick = { viewModel.setSearching(true) },
                )
                menu()
            }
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
                    selecting = selecting,
                    selected = selected,
                    onClick = { onClick(it.id) },
                    onLongClick = { onLongClick(it.id) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        itemKeys += "profile-header"
        stickySection(key = "profile-header") { stringResource(R.string.feature_contacts_my_profile) }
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
        if (state.frequent.isNotEmpty()) {
            itemKeys += "frequent-header"
            stickySection(key = "frequent-header") { stringResource(R.string.feature_contacts_frequent) }
            state.frequent.forEachIndexed { index, contact ->
                val last = state.frequent.size - 1
                keyedItem(
                    itemKeys,
                    "frequent-${contact.id}",
                    contentType = if (index ==
                        last
                    ) {
                        CARD_END
                    } else {
                        "contact"
                    },
                ) {
                    Column(Modifier.animateItem().groupedItem(roundTop = index == 0, roundBottom = index == last)) {
                        ContactRow(
                            contact = contact,
                            displayName = name(contact),
                            selecting = selecting,
                            selected = contact.id in selected,
                            onClick = { onClick(contact.id) },
                            onLongClick = { onLongClick(contact.id) },
                            sharedAvatar = false,
                        )
                        if (index < last) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = ContactNameStart, end = ParloSpacing.rowInset),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            )
                        }
                    }
                }
            }
        }
        if (state.loading) skeletonCard(key = "loading")
        if (state.sections.isEmpty() && !state.loading) {
            val noContacts = state.total == 0
            keyedItem(itemKeys, "empty") {
                EmptyState(
                    icon = Icons.Filled.Contacts,
                    title = stringResource(
                        if (noContacts) R.string.feature_contacts_empty_title else R.string.feature_contacts_no_matches,
                    ),
                    message = if (noContacts) stringResource(R.string.feature_contacts_empty_message) else null,
                    modifier = Modifier.animateItem().padding(top = 32.dp),
                    action = if (noContacts) {
                        {
                            ParloButton(
                                text = stringResource(R.string.feature_contacts_add),
                                onClick = { navigator.editContact(ContactEditKey()) },
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
        state.sections.forEach { section ->
            itemKeys += letterKey(section.letter)
            stickySection(key = letterKey(section.letter)) { section.letter }
            section.contacts.forEachIndexed { index, contact ->
                val endsCard = index == section.contacts.size - 1
                keyedItem(itemKeys, contact.id, contentType = if (endsCard) CARD_END else "contact") {
                    val number = numbers[contact.id]
                    SwipeActionsRow(
                        startAction = number?.let {
                            SwipeAction(Icons.Filled.Call, callLabel, ParloGreen) { onCall(it) }
                        },
                        endAction = number?.let {
                            SwipeAction(Icons.AutoMirrored.Filled.Message, messageLabel, accent) { onMessage(it) }
                        },
                        enabled = !selecting,
                        modifier = Modifier.groupedItem(index, section.contacts.size).animateItem(),
                    ) {
                        Column {
                            ContactRow(
                                contact = contact,
                                displayName = name(contact),
                                selecting = selecting,
                                selected = contact.id in selected,
                                onClick = { onClick(contact.id) },
                                onLongClick = { onLongClick(contact.id) },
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
internal fun AccountPickerSheet(
    accounts: List<ContactAccount>,
    onPick: (ContactAccount) -> Unit,
    onDismiss: () -> Unit,
) {
    ParloSheet(onDismiss) { close ->
        SectionHeader(stringResource(R.string.feature_contacts_save_to))
        accounts.forEach { account ->
            ParloRow(
                title = if (account.isDevice) stringResource(R.string.feature_contacts_device) else account.label,
                subtitle = account.type,
                // Slide the sheet away first, then hand the pick over.
                onClick = { close { onPick(account) } },
            )
        }
        Box(Modifier.navigationBarsPadding().padding(bottom = 16.dp))
    }
}
