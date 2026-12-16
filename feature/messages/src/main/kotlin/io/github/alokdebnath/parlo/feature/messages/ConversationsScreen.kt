package io.github.alokdebnath.parlo.feature.messages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.BottomAction
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyPage
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.HideTabBar
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ReportContentReady
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.component.SearchableActions
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.SelectableLeading
import io.github.alokdebnath.parlo.core.designsystem.component.SelectionBars
import io.github.alokdebnath.parlo.core.designsystem.component.SwipeAction
import io.github.alokdebnath.parlo.core.designsystem.component.SwipeActionsRow
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.noResults
import io.github.alokdebnath.parlo.core.designsystem.component.rememberLastNonNull
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.resultsCaption
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.component.singleCard
import io.github.alokdebnath.parlo.core.designsystem.component.skeletonCard
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import io.github.alokdebnath.parlo.core.messaging.MessagesRepository
import io.github.alokdebnath.parlo.core.messaging.SmsRole
import io.github.alokdebnath.parlo.core.model.MessageHit
import kotlinx.serialization.Serializable

/** The Messages tab. */
@Serializable
data object MessagesKey : NavKey

/** Archived conversations. */
@Serializable
data object ArchivedConversationsKey : NavKey

/** Conversations in the trash. */
@Serializable
data object ConversationTrashKey : NavKey

@Composable
fun ConversationsScreen(
    onOpenConversation: (threadId: Long) -> Unit,
    onNewConversation: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    folder: ConversationFolder = ConversationFolder.Inbox,
    onOpenFolder: (ConversationFolder) -> Unit = {},
    onOpenStarred: () -> Unit = {},
    onOpenReminders: () -> Unit = {},
    onBack: () -> Unit = {},
    viewModel: ConversationsViewModel = hiltViewModel<ConversationsViewModel, ConversationsViewModel.Factory>(
        key = "conversations-$folder",
    ) { it.create(folder) },
) {
    if (folder != ConversationFolder.Inbox) HideTabBar()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReportContentReady(!state.loading || !state.canRead)
    LifecycleResumeEffect(Unit) {
        viewModel.refreshAccess()
        onPauseOrDispose {}
    }
    val context = LocalContext.current
    val roleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refreshAccess()
    }
    val askForRole: () -> Unit = { SmsRole.requestIntent(context)?.let(roleRequest::launch) }
    val messenger = rememberMessenger()
    val resources = LocalResources.current
    val undoLabel = stringResource(R.string.feature_messages_undo)
    var confirmEmptyTrash by rememberSaveable { mutableStateOf(false) }
    var confirmDeleteForever by rememberSaveable { mutableStateOf(false) }
    val trashed: (Collection<Long>) -> Unit = { ids ->
        messenger.show(
            resources.getQuantityString(R.plurals.feature_messages_trashed, ids.size, ids.size),
            undoLabel,
        ) { viewModel.restore(ids) }
    }

    Box(modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state.canRead,
            transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
            label = "access",
        ) { canRead ->
            if (!canRead && folder == ConversationFolder.Inbox) {
                SetUpPage(onSetUp = askForRole)
            } else {
                ConversationList(
                    state = state,
                    viewModel = viewModel,
                    onOpenConversation = onOpenConversation,
                    onNewConversation = onNewConversation,
                    onOpenSettings = onOpenSettings,
                    onOpenFolder = onOpenFolder,
                    onOpenStarred = onOpenStarred,
                    onOpenReminders = onOpenReminders,
                    onBack = onBack,
                    onSetUp = askForRole,
                    onEmptyTrash = { confirmEmptyTrash = true },
                    onDelete = { threadId ->
                        viewModel.delete(threadId)
                        trashed(listOf(threadId))
                    },
                )
            }
        }

        val count = state.selected.size
        SelectionBars(
            visible = state.selecting,
            title = pluralStringResource(R.plurals.feature_messages_selected, count, count),
            allSelected = count > 0 && count == state.shown.size,
            onToggleAll = { if (count == state.shown.size) viewModel.clearSelection() else viewModel.selectAll() },
            onCancel = viewModel::clearSelection,
            actions = selectionActions(
                state = state,
                viewModel = viewModel,
                onTrashed = trashed,
                onArchived = { ids ->
                    messenger.show(
                        resources.getQuantityString(R.plurals.feature_messages_archived, ids.size, ids.size),
                        undoLabel,
                    ) { viewModel.setArchived(ids, false) }
                },
                onRestored = { restored ->
                    messenger.show(resources.getQuantityString(R.plurals.feature_messages_restored, restored, restored))
                },
                onDeleteForever = { confirmDeleteForever = true },
            ),
        )
    }

    ParloDialog(
        visible = confirmEmptyTrash,
        destructive = true,
        text = stringResource(R.string.feature_messages_empty_trash_confirm),
        confirmLabel = stringResource(R.string.feature_messages_empty_trash),
        onConfirm = viewModel::emptyTrash,
        onDismiss = { confirmEmptyTrash = false },
    )
    ParloDialog(
        visible = confirmDeleteForever,
        destructive = true,
        text = stringResource(R.string.feature_messages_delete_forever_confirm),
        confirmLabel = stringResource(R.string.feature_messages_delete_forever),
        onConfirm = { viewModel.deleteSelected() },
        onDismiss = { confirmDeleteForever = false },
    )
}

/** What the selection bar offers: different in the inbox, Archived and the trash. */
@Composable
private fun selectionActions(
    state: ConversationsUiState,
    viewModel: ConversationsViewModel,
    onTrashed: (Collection<Long>) -> Unit,
    onArchived: (Collection<Long>) -> Unit,
    onRestored: (Int) -> Unit,
    onDeleteForever: () -> Unit,
): List<BottomAction> {
    val count = state.selected.size
    val selection = state.selectedItems
    val folder = state.folder
    if (folder == ConversationFolder.Trash) {
        return listOf(
            BottomAction(
                ParloIcons.Restore,
                stringResource(R.string.feature_messages_restore),
                onClick = { onRestored(viewModel.restoreSelected()) },
                enabled = count > 0,
            ),
            BottomAction(
                ParloIcons.Trash,
                stringResource(R.string.feature_messages_delete_forever),
                onClick = onDeleteForever,
                enabled = count > 0 && state.isDefault,
                color = MaterialTheme.colorScheme.error,
            ),
        )
    }
    val allPinned = selection.isNotEmpty() && selection.all { it.conversation.pinned }
    val allMuted = selection.isNotEmpty() && selection.all { it.conversation.muted }
    val archived = folder == ConversationFolder.Archived
    return listOfNotNull(
        BottomAction(
            ParloIcons.Pin,
            stringResource(if (allPinned) R.string.feature_messages_unpin else R.string.feature_messages_pin),
            onClick = viewModel::togglePinSelected,
            enabled = count > 0,
        ).takeIf { folder == ConversationFolder.Inbox },
        BottomAction(
            if (archived) ParloIcons.Unarchive else ParloIcons.Archive,
            stringResource(if (archived) R.string.feature_messages_unarchive else R.string.feature_messages_archive),
            onClick = {
                val ids = viewModel.archiveSelected()
                if (!archived) onArchived(ids)
            },
            enabled = count > 0,
        ),
        BottomAction(
            ParloIcons.BellOff,
            stringResource(if (allMuted) R.string.feature_messages_unmute else R.string.feature_messages_mute),
            onClick = viewModel::toggleMuteSelected,
            enabled = count > 0,
        ),
        BottomAction(
            ParloIcons.EnvelopeSimple,
            stringResource(R.string.feature_messages_mark_read),
            onClick = viewModel::markReadSelected,
            enabled = selection.any { it.unread },
        ),
        BottomAction(
            ParloIcons.Trash,
            stringResource(R.string.feature_messages_delete),
            onClick = { onTrashed(viewModel.deleteSelected()) },
            enabled = count > 0,
            color = MaterialTheme.colorScheme.error,
        ),
    )
}

/** Before Parlo may read messages: what the tab is for and one button to make Parlo the messaging app. */
@Composable
private fun SetUpPage(onSetUp: () -> Unit) {
    EmptyPage(
        title = stringResource(R.string.feature_messages_title),
        icon = ParloIcons.ChatCircleDots,
        heading = stringResource(R.string.feature_messages_setup_title),
        message = stringResource(R.string.feature_messages_setup_message),
        action = {
            ParloButton(text = stringResource(R.string.feature_messages_setup_action), onClick = onSetUp)
        },
    )
}

@Composable
private fun ConversationList(
    state: ConversationsUiState,
    viewModel: ConversationsViewModel,
    onOpenConversation: (Long) -> Unit,
    onNewConversation: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFolder: (ConversationFolder) -> Unit,
    onOpenStarred: () -> Unit,
    onOpenReminders: () -> Unit,
    onBack: () -> Unit,
    onSetUp: () -> Unit,
    onEmptyTrash: () -> Unit,
    onDelete: (Long) -> Unit,
) {
    val listState = rememberLazyListState()
    val folder = state.folder
    val unread = state.unreadConversations
    val resultsText = pluralStringResource(R.plurals.feature_messages_results, state.shown.size, state.shown.size)
    val noResultsText = stringResource(R.string.feature_messages_no_results, state.query.trim())
    val noFilterResultsText = stringResource(R.string.feature_messages_search_filter_none)
    val noTextLabel = stringResource(R.string.feature_messages_search_hit_picture)
    val hitsHeader = stringResource(R.string.feature_messages_search_messages)
    val trashNote = pluralStringResource(R.plurals.feature_messages_trash_note, TRASH_DAYS, TRASH_DAYS)
    val archivedLabel = if (state.archivedCount > 0) {
        stringResource(R.string.feature_messages_archived_count, state.archivedCount)
    } else {
        stringResource(R.string.feature_messages_archived_title)
    }
    val menu = when (folder) {
        ConversationFolder.Inbox -> listOf(
            MenuEntry(stringResource(R.string.feature_messages_starred), onClick = onOpenStarred),
            MenuEntry(stringResource(R.string.feature_messages_reminders), onClick = onOpenReminders),
            MenuEntry(archivedLabel, onClick = { onOpenFolder(ConversationFolder.Archived) }),
            MenuEntry(
                stringResource(R.string.feature_messages_trash_title),
                onClick = { onOpenFolder(ConversationFolder.Trash) },
            ),
            MenuEntry(stringResource(R.string.feature_messages_settings), onClick = onOpenSettings),
        )

        ConversationFolder.Archived -> emptyList()

        ConversationFolder.Trash -> listOf(
            MenuEntry(
                stringResource(R.string.feature_messages_empty_trash),
                destructive = true,
                enabled = state.items.isNotEmpty() && state.isDefault,
                onClick = onEmptyTrash,
            ),
        )
    }
    LargeHeaderList(
        title = stringResource(
            when (folder) {
                ConversationFolder.Inbox -> R.string.feature_messages_title
                ConversationFolder.Archived -> R.string.feature_messages_archived_title
                ConversationFolder.Trash -> R.string.feature_messages_trash_title
            },
        ),
        state = listState,
        subtitle = unread.takeIf { it > 0 && folder == ConversationFolder.Inbox }?.let {
            pluralStringResource(R.plurals.feature_messages_unread, it, it)
        },
        navigationIcon = if (folder == ConversationFolder.Inbox) null else ({ ParloBackButton(onBack) }),
        actions = {
            AnimatedVisibility(
                visible = !state.selecting,
                enter = fadeIn(ParloMotion.standard()),
                exit = fadeOut(ParloMotion.standard()),
            ) {
                Row {
                    if (folder == ConversationFolder.Inbox) {
                        SearchableActions(
                            searching = state.searching,
                            query = viewModel.searchField,
                            onClose = { viewModel.setSearching(false) },
                            hint = stringResource(R.string.feature_messages_search_hint),
                            closeLabel = stringResource(R.string.feature_messages_close),
                        ) {
                            ParloIconButton(
                                ParloIcons.PencilSimple,
                                contentDescription = stringResource(R.string.feature_messages_new),
                                onClick = onNewConversation,
                            )
                            ParloIconButton(
                                ParloIcons.MagnifyingGlass,
                                contentDescription = stringResource(R.string.feature_messages_search),
                                onClick = { viewModel.setSearching(true) },
                            )
                            MoreMenuButton(stringResource(R.string.feature_messages_more), entries = menu)
                        }
                    } else if (menu.isNotEmpty()) {
                        MoreMenuButton(stringResource(R.string.feature_messages_more), entries = menu)
                    }
                }
            }
        },
    ) {
        // Reading works without the role, but nothing arrives or sends until Parlo is the messaging app.
        if (!state.isDefault && !state.hasSearch && folder == ConversationFolder.Inbox) {
            singleCard(key = "not-default") { NotDefaultCard(onSetUp) }
        }
        if (folder == ConversationFolder.Trash && state.items.isNotEmpty()) {
            item(key = "trash-note", contentType = "note") {
                Text(
                    trashNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp).animateItem(),
                )
            }
        }
        if (state.searching && folder == ConversationFolder.Inbox) {
            searchFilterItems(
                applied = state.searchFilters,
                offered = state.offeredFilters,
                showOffered = !state.hasQuery,
                onApply = viewModel::addSearchFilter,
                onRemove = viewModel::removeSearchFilter,
            )
        }
        if (state.filters.size > 1 && !state.hasSearch && !state.searching) {
            item(key = "filters", contentType = "filters") {
                FilterChips(state.filters, state.filter, viewModel::setFilter, Modifier.animateItem())
            }
        }
        if (state.loading) skeletonCard(key = "loading")
        if (state.hasSearch && state.shown.isNotEmpty()) resultsCaption(key = "results-caption", text = resultsText)
        if (!state.loading && state.hasSearch && state.shown.isEmpty() && state.hits.isEmpty()) {
            noResults(
                key = "no-results",
                icon = ParloIcons.MagnifyingGlassMinus,
                title = if (state.hasQuery) noResultsText else noFilterResultsText,
            )
        } else if (state.shown.isEmpty() && !state.loading && !state.hasSearch) {
            item(key = "empty", contentType = "empty") {
                EmptyFolder(folder, state.filter, onNewConversation, Modifier.animateItem().padding(top = 32.dp))
            }
        }
        val items = state.shown
        val last = items.lastIndex
        itemsIndexed(
            items,
            key = { _, item -> item.key },
            contentType = { index, _ -> if (index == last) CARD_END else "conversation" },
        ) { index, item ->
            Column(Modifier.groupedItem(roundTop = index == 0, roundBottom = index == last).animateItem()) {
                ConversationRow(
                    item = item,
                    selecting = state.selecting,
                    selected = item.key in state.selected,
                    onClick = {
                        if (state.selecting) viewModel.toggleSelected(item.key) else onOpenConversation(item.key)
                    },
                    onLongClick = { viewModel.toggleSelected(item.key) },
                    onCall = viewModel::call,
                    onDelete = { onDelete(item.key) },
                    canDelete = state.isDefault && folder != ConversationFolder.Trash,
                )
                AnimatedVisibility(
                    visible = index < last,
                    enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
                    exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
                ) {
                    RowDivider(start = ROW_TEXT_START)
                }
            }
        }
        // Messages whose text matches, wherever they are.
        if (state.hasSearch && state.hits.isNotEmpty()) {
            item(key = "hits-header", contentType = "header") { SectionHeader(hitsHeader, Modifier.animateItem()) }
            val hits = state.hits
            itemsIndexed(
                hits,
                key = { _, hit -> "hit-${hit.key.kind}-${hit.key.id}" },
                contentType = { _, _ -> "hit" },
            ) { index, hit ->
                Column(
                    Modifier.groupedItem(
                        roundTop = index == 0,
                        roundBottom = index == hits.lastIndex,
                    ).animateItem(),
                ) {
                    HitRow(hit, state.items, state.query, noTextLabel, onClick = {
                        onOpenConversation(hit.threadId)
                    })
                    if (index < hits.lastIndex) RowDivider()
                }
            }
        }
    }
}

@Composable
private fun EmptyFolder(folder: ConversationFolder, filter: ConversationFilter, onNew: () -> Unit, modifier: Modifier) {
    when {
        folder == ConversationFolder.Archived -> EmptyState(
            icon = ParloIcons.Archive,
            title = stringResource(R.string.feature_messages_archived_empty),
            message = stringResource(R.string.feature_messages_archived_empty_message),
            modifier = modifier,
        )

        folder == ConversationFolder.Trash -> EmptyState(
            icon = ParloIcons.Trash,
            title = stringResource(R.string.feature_messages_trash_empty),
            message = null,
            modifier = modifier,
        )

        filter != ConversationFilter.All -> EmptyState(
            icon = ParloIcons.FunnelSimple,
            title = stringResource(R.string.feature_messages_filter_empty),
            message = null,
            modifier = modifier,
        )

        else -> EmptyState(
            icon = ParloIcons.ChatCircleDots,
            title = stringResource(R.string.feature_messages_empty_title),
            message = stringResource(R.string.feature_messages_empty_message),
            modifier = modifier,
            action = {
                ParloButton(
                    text = stringResource(R.string.feature_messages_new),
                    onClick = onNew,
                    style = ButtonStyle.Tonal,
                    backdrop = Backdrop.Page,
                )
            },
        )
    }
}

/** One pill per kind of conversation; the chosen one fills with the accent. */
@Composable
private fun FilterChips(
    filters: List<ConversationFilter>,
    selected: ConversationFilter,
    onSelect: (ConversationFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier.fillMaxWidth().padding(vertical = 4.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(filters, key = { it.name }) { filter ->
            val on = filter == selected
            val colors = MaterialTheme.colorScheme
            val fill by animateColorAsState(
                if (on) colors.primary else colors.raisedOn(Backdrop.Page),
                ParloMotion.standard(),
                label = "chip fill",
            )
            val text by animateColorAsState(
                if (on) colors.onPrimary else colors.onSurface,
                ParloMotion.standard(),
                label = "chip text",
            )
            Box(
                Modifier
                    .animateItem()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(fill)
                    .pressable(onClick = { onSelect(filter) }, pressedScale = PressScale.Button, role = Role.Tab)
                    .semantics { this.selected = on }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(filter.label()), style = MaterialTheme.typography.labelLarge, color = text)
            }
        }
    }
}

private fun ConversationFilter.label(): Int = when (this) {
    ConversationFilter.All -> R.string.feature_messages_filter_all
    ConversationFilter.Personal -> R.string.feature_messages_filter_personal
    ConversationFilter.Codes -> R.string.feature_messages_filter_codes
    ConversationFilter.Transactions -> R.string.feature_messages_filter_transactions
    ConversationFilter.Updates -> R.string.feature_messages_filter_updates
    ConversationFilter.Offers -> R.string.feature_messages_filter_offers
    ConversationFilter.Blocked -> R.string.feature_messages_filter_blocked
}

@Composable
private fun HitRow(
    hit: MessageHit,
    conversations: List<ConversationItem>,
    query: String,
    noTextLabel: String,
    onClick: () -> Unit,
) {
    val title = conversations.firstOrNull { it.key == hit.threadId }?.title ?: displayAddress(hit.address)
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, role = null, pressedScale = 1f)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                rememberShortStamp(hit.dateMillis),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            highlighted(excerpt(hit.body.ifBlank { noTextLabel }, query), query, accent),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NotDefaultCard(onSetUp: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.feature_messages_not_default_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            stringResource(R.string.feature_messages_not_default_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ParloButton(
            text = stringResource(R.string.feature_messages_setup_action),
            onClick = onSetUp,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ConversationRow(
    item: ConversationItem,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCall: (String) -> Unit,
    onDelete: () -> Unit,
    canDelete: Boolean,
) {
    val conversation = item.conversation
    val callLabel = stringResource(R.string.feature_messages_call)
    val deleteLabel = stringResource(R.string.feature_messages_delete)
    val number = conversation.addresses.singleOrNull()
    SwipeActionsRow(
        // A group or a business sender has no one number to call.
        startAction = number?.takeIf(::isDialable)?.let {
            SwipeAction(ParloIcons.PhoneFill, callLabel, MaterialTheme.colorScheme.primary) { onCall(it) }
        },
        // Only the messaging app may delete; until then the row offers no Delete.
        endAction = if (canDelete) {
            SwipeAction(ParloIcons.Trash, deleteLabel, MaterialTheme.colorScheme.error, onTrigger = onDelete)
        } else {
            null
        },
        enabled = !selecting,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .pressable(onClick = onClick, onLongClick = onLongClick, role = null, pressedScale = 1f)
                .heightIn(min = 76.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SelectableLeading(selecting = selecting, selected = selected, size = 48.dp) {
                if (conversation.isGroup) {
                    GroupAvatar()
                } else {
                    Avatar(name = item.people.firstOrNull()?.name ?: item.title, photoUri = item.photoUri, size = 48.dp)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (item.unread) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    StateIcon(conversation.pinned, ParloIcons.Pin, R.string.feature_messages_pinned)
                    StateIcon(conversation.muted, ParloIcons.BellOff, R.string.feature_messages_muted)
                    StateIcon(item.likelySpam, ParloIcons.ShieldWarning, R.string.feature_messages_likely_spam)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (conversation.hasError) {
                        Icon(
                            ParloIcons.WarningCircle,
                            contentDescription = stringResource(R.string.feature_messages_not_sent),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    val snippetColor by animateColorAsState(
                        with(MaterialTheme.colorScheme) { if (item.unread) onSurface else onSurfaceVariant },
                        ParloMotion.standard(),
                        label = "snippet",
                    )
                    val draft = conversation.draft
                    Text(
                        if (draft != null) {
                            stringResource(R.string.feature_messages_draft, draft)
                        } else {
                            conversation.snippet.ifBlank {
                                if (conversation.hasAttachment) {
                                    stringResource(
                                        R.string.feature_messages_attachment,
                                    )
                                } else {
                                    ""
                                }
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (draft != null) MaterialTheme.colorScheme.error else snippetColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    rememberShortStamp(conversation.dateMillis),
                    style = MaterialTheme.typography.labelMedium,
                    color = with(MaterialTheme.colorScheme) { if (item.unread) primary else onSurfaceVariant },
                )
                UnreadBadge(conversation.unreadCount)
            }
        }
    }
}

/** A small icon next to the name (pinned, muted), growing in and out as the state changes. */
@Composable
private fun StateIcon(visible: Boolean, icon: ImageVector, description: Int) {
    val label = stringResource(description)
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(ParloMotion.bouncy()) + fadeIn(ParloMotion.standard()),
        exit = scaleOut(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun UnreadBadge(count: Int?) {
    val shown = rememberLastNonNull(count?.takeIf { it > 0 } ?: if (count == null) PENDING_COUNT else null)
        ?: return
    val label = if (shown == PENDING_COUNT) {
        stringResource(R.string.feature_messages_unread_pending)
    } else {
        pluralStringResource(R.plurals.feature_messages_unread_messages, shown, shown)
    }
    AnimatedVisibility(
        visible = count != 0,
        enter = scaleIn(ParloMotion.bouncy()) + fadeIn(ParloMotion.standard()),
        exit = scaleOut(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
    ) {
        Box(
            Modifier
                .heightIn(min = 20.dp)
                .widthIn(min = 20.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .padding(horizontal = 6.dp)
                .clearAndSetSemantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = shown,
                transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                label = "unread count",
            ) { value ->
                Text(
                    when {
                        value == PENDING_COUNT -> "•"
                        value > MAX_BADGE -> "$MAX_BADGE+"
                        else -> value.toString()
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun GroupAvatar(size: Dp = 48.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            ParloIcons.UsersThree,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

/** Whether [address] is a phone number one can call, rather than a business sender's name such as "AX-HDFCBK". */
internal fun isDialable(address: String): Boolean = address.count(Char::isDigit) >= MIN_DIALABLE_DIGITS &&
    address.none { it.isLetter() }

private const val PENDING_COUNT = -1
private const val MAX_BADGE = 99
private const val MIN_DIALABLE_DIGITS = 3
private const val TRASH_DAYS = MessagesRepository.TRASH_DAYS
private val ROW_TEXT_START = 84.dp
