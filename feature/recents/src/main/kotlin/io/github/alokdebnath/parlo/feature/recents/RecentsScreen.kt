package io.github.alokdebnath.parlo.feature.recents

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.AudioClipPlayer
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.BottomAction
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyPage
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ReportContentReady
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.component.SearchableActions
import io.github.alokdebnath.parlo.core.designsystem.component.SelectionBars
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.noResults
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.resultsCaption
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.component.singleCard
import io.github.alokdebnath.parlo.core.designsystem.component.skeletonCard
import io.github.alokdebnath.parlo.core.designsystem.component.stickySection
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDayLabel
import io.github.alokdebnath.parlo.core.designsystem.format.rememberTimeOfDay
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object RecentsKey : NavKey

@Composable
fun RecentsScreen(
    onOpenDetails: (number: String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens all call recordings; null in builds without recording. */
    onOpenRecordings: (() -> Unit)? = null,
    /** Opens the keypad, offered when there are no calls yet. */
    onOpenKeypad: () -> Unit = {},
    /** Opens the Record calls settings, where "Turn on" lands when the recorder cannot start by itself. */
    onOpenRecordingSettings: () -> Unit = {},
    viewModel: RecentsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReportContentReady(!state.loading)
    val notices by viewModel.notices.collectAsStateWithLifecycle()
    val openRecordingSettings by rememberUpdatedState(onOpenRecordingSettings)
    LaunchedEffect(viewModel) { viewModel.needsUser.collect { openRecordingSettings() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmBlockSelected by rememberSaveable { mutableStateOf(false) }
    // The count when the question opened, so it doesn't change while the card closes.
    var blockCount by rememberSaveable { mutableIntStateOf(0) }
    val messenger = rememberMessenger()
    val resources = LocalResources.current
    val undoLabel = stringResource(R.string.feature_recents_undo)

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermission()
        viewModel.onShown()
        onPauseOrDispose {}
    }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refreshPermission()
    }

    Box(modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state.hasPermission,
            transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
            label = "permission",
        ) { granted ->
            when {
                !granted -> EmptyPage(
                    title = stringResource(R.string.feature_recents_title),
                    icon = ParloIcons.ClockCounterClockwise,
                    heading = stringResource(R.string.feature_recents_permission_title),
                    message = stringResource(R.string.feature_recents_permission_message),
                    action = {
                        ParloButton(
                            text = stringResource(R.string.feature_recents_permission_action),
                            onClick = {
                                permissionRequest.launch(
                                    arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS),
                                )
                            },
                        )
                    },
                )

                else -> RecentsList(
                    state = state,
                    notices = notices,
                    viewModel = viewModel,
                    onOpenDetails = onOpenDetails,
                    onOpenKeypad = onOpenKeypad,
                    menu = {
                        RecentsMenu(
                            onRecordings = onOpenRecordings,
                            onSettings = onOpenSettings,
                        )
                    },
                )
            }
        }

        val count = state.selected.size
        SelectionBars(
            visible = state.selecting,
            title = pluralStringResource(R.plurals.feature_recents_selected, count, count),
            allSelected = count > 0 && count == state.allGroups.size,
            onToggleAll = { if (count == state.allGroups.size) viewModel.clearSelection() else viewModel.selectAll() },
            onCancel = viewModel::clearSelection,
            actions = listOf(
                BottomAction(
                    ParloIcons.Prohibit,
                    stringResource(R.string.feature_recents_block),
                    onClick = {
                        blockCount = count
                        confirmBlockSelected = true
                    },
                    enabled = count > 0,
                ),
                BottomAction(
                    ParloIcons.Trash,
                    stringResource(R.string.feature_recents_delete),
                    onClick = {
                        // No confirmation: the delete can be undone from its message.
                        val deleted = viewModel.deleteSelected()
                        messenger.show(
                            resources.getQuantityString(R.plurals.feature_recents_deleted_count, deleted, deleted),
                            undoLabel,
                            viewModel::undoDelete,
                        )
                    },
                    enabled = count > 0,
                    color = MaterialTheme.colorScheme.error,
                ),
            ),
        )
    }

    ParloDialog(
        visible = confirmBlockSelected,
        destructive = true,
        text = pluralStringResource(R.plurals.feature_recents_block_confirm, blockCount, blockCount),
        confirmLabel = stringResource(R.string.feature_recents_block),
        onConfirm = {
            scope.launch {
                val count = viewModel.blockSelected()
                messenger.show(resources.getQuantityString(R.plurals.feature_recents_blocked_count, count, count))
            }
        },
        onDismiss = { confirmBlockSelected = false },
    )
}

@Composable
private fun RecentsList(
    state: RecentsUiState,
    notices: List<RecentsNotice>,
    viewModel: RecentsViewModel,
    onOpenDetails: (String) -> Unit,
    onOpenKeypad: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val messenger = rememberMessenger()
    val undoLabel = stringResource(R.string.feature_recents_undo)
    val typedForgottenText = stringResource(R.string.feature_recents_typed_forgotten)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val updateAction = rememberUpdateAction(onUpdate = viewModel::updateApp)
    val resultsText = pluralStringResource(R.plurals.feature_recents_results, state.results.size, state.results.size)
    val noResultsText = stringResource(R.string.feature_recents_no_results, state.query.trim())
    LargeHeaderList(
        title = stringResource(R.string.feature_recents_title),
        state = listState,
        subtitle = state.newMissed.takeIf { it > 0 }?.let {
            pluralStringResource(R.plurals.feature_recents_new_missed, it, it)
        },
        actions = {
            // Selection brings its own bar; the page's actions step aside.
            AnimatedVisibility(
                visible = !state.selecting,
                enter = fadeIn(ParloMotion.standard()),
                exit = fadeOut(ParloMotion.standard()),
            ) {
                Row {
                    SearchableActions(
                        searching = state.searching,
                        query = state.query,
                        onQueryChange = viewModel::setQuery,
                        onClose = { viewModel.setSearching(false) },
                        hint = stringResource(R.string.feature_recents_search_hint),
                        closeLabel = stringResource(R.string.feature_recents_close),
                    ) {
                        FilterButton(
                            selected = state.filter,
                            voicemail = state.voicemailSupported,
                            onSelect = viewModel::setFilter,
                        )
                        ParloIconButton(
                            ParloIcons.MagnifyingGlass,
                            contentDescription = stringResource(R.string.feature_recents_search),
                            onClick = { viewModel.setSearching(true) },
                        )
                        menu()
                    }
                }
            }
        },
    ) {
        // A search is about finding a call: the cards worth a look step aside until it ends.
        if (!state.hasQuery) {
            notices.forEach { notice ->
                singleCard(key = "notice-${notice.key}") {
                    NoticeCard(
                        notice = notice,
                        onAction = {
                            when (notice) {
                                is RecentsNotice.RecordingPaused -> viewModel.resumeRecording(notice.action)

                                is RecentsNotice.NewVoiceMessages -> {
                                    viewModel.showVoicemail()
                                    scope.launch { listState.animateScrollToItem(0) }
                                }

                                is RecentsNotice.AppUpdate -> updateAction(notice)
                            }
                        },
                        onDismiss = { viewModel.dismiss(notice) },
                    )
                }
            }
        }
        item(key = "filters", contentType = "filters") {
            // A filter that is on stays visible, and one tap clears it.
            AnimatedVisibility(
                visible = state.filter != RecentsFilter.All,
                enter = expandVertically(ParloMotion.standard()) + fadeIn(),
                exit = shrinkVertically(ParloMotion.standard()) + fadeOut(),
            ) {
                ActiveFilter(state.filter, onClear = { viewModel.setFilter(RecentsFilter.All) })
            }
        }
        if (state.unmatchedVoiceMessages.isNotEmpty()) {
            stickySection(key = "vm-header") { stringResource(R.string.feature_recents_voice_messages) }
            state.unmatchedVoiceMessages.forEachIndexed { index, message ->
                item(key = "vm-${message.id}", contentType = "voice-message") {
                    VoiceMessageRow(
                        message = message,
                        name = state.names[message.phoneNumber] ?: message.contactName,
                        onPlay = { viewModel.markHeard(message) },
                        modifier = Modifier.groupedItem(index, state.unmatchedVoiceMessages.size).animateItem(),
                    )
                }
            }
        }
        if (state.loading) skeletonCard(key = "loading", caption = true)
        if (state.hasQuery && state.results.isNotEmpty()) {
            resultsCaption(
                key = "results-caption",
                text = resultsText,
            )
        }
        if (state.hasQuery && state.results.isEmpty() && !state.loading) {
            noResults(
                key = "no-results",
                icon = ParloIcons.MagnifyingGlassMinus,
                title = noResultsText,
            )
        } else if (state.sections.isEmpty() && state.results.isEmpty() && state.unmatchedVoiceMessages.isEmpty() &&
            !state.loading
        ) {
            item(key = "empty", contentType = "empty") {
                EmptyState(
                    icon = ParloIcons.ClockCounterClockwise,
                    title = if (state.isEmpty) {
                        stringResource(R.string.feature_recents_empty_title)
                    } else {
                        stringResource(R.string.feature_recents_no_matches)
                    },
                    message = if (state.isEmpty) stringResource(R.string.feature_recents_empty_message) else null,
                    modifier = Modifier.animateItem().padding(top = 32.dp),
                    action = if (state.isEmpty) {
                        {
                            ParloButton(
                                text = stringResource(R.string.feature_recents_open_keypad),
                                onClick = onOpenKeypad,
                                style = ButtonStyle.Tonal,
                                backdrop = Backdrop.Page,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
        fun LazyListScope.callItems(items: List<RecentItem>) {
            // The expanded call lifts out of its day's card into a card of its own, as on One UI.
            val open = if (state.selecting) -1 else items.indexOfFirst { it.key == state.expandedKey }
            val last = items.size - 1
            items.forEachIndexed { index, item ->
                val group = item.group
                // The last row of a card, or a call lifted into a card of its own, ends a card.
                val endsCard = index == last || (open >= 0 && (index == open || index + 1 == open))
                item(key = group.key, contentType = if (endsCard) CARD_END else "call") {
                    val number = group.latest.number
                    Column(
                        Modifier
                            .groupedItem(
                                roundTop = index == 0 || (open >= 0 && (index == open || index - 1 == open)),
                                roundBottom = index == last || (open >= 0 && (index == open || index + 1 == open)),
                                gapTop = index == open && index > 0,
                                gapBottom = index == open && index < last,
                            )
                            .animateItem(),
                    ) {
                        RecentRow(
                            group = group,
                            name = item.name,
                            photoUri = state.photos[item.group.latest.number],
                            match = item.match,
                            recordings = item.recordings,
                            voiceMessages = item.voiceMessages,
                            typedDigits = item.typedDigits,
                            onCallTyped = viewModel::call,
                            onDeleteTyped = { typed ->
                                viewModel.deleteTypedDigits(typed)
                                messenger.show(typedForgottenText, undoLabel) {
                                    viewModel.restoreTypedDigits(typed)
                                }
                            },
                            note = item.note,
                            onSaveNote = viewModel::saveNote,
                            onDeleteNote = viewModel::deleteNote,
                            onPlayVoiceMessage = viewModel::markHeard,
                            expanded = state.expandedKey == group.key,
                            selecting = state.selecting,
                            selected = group.key in state.selected,
                            // Nothing here reads the screen's state, so a tap that opens one row
                            // leaves every other row's handlers, and the row itself, unchanged.
                            onClick = { viewModel.tap(group) },
                            onLongClick = { viewModel.toggleSelected(group) },
                            onCall = { viewModel.call(number) },
                            onMessage = { ExternalActions.message(context, number) },
                            onDetails = { onOpenDetails(number) },
                        )
                        AnimatedVisibility(
                            visible = index < last && index != open && index + 1 != open,
                            enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
                            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
                        ) {
                            // From the name's start to just short of the card's edge, as One UI.
                            RowDivider(start = RECENT_TEXT_START)
                        }
                    }
                }
            }
        }
        state.sections.forEach { section ->
            stickySection(key = "day-${section.day}") { rememberDayLabel(section.day) }
            callItems(section.items)
        }
        callItems(state.results)
    }
}

/** A voice message shown on its own: who left it, when, and a player. */
@Composable
private fun VoiceMessageRow(message: VoiceMessage, name: String?, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(name = name, size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    text =
                        name ?: message.phoneNumber.ifEmpty { stringResource(R.string.feature_recents_unknown_caller) },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (message.isNew) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(
                        if (message.isNew) {
                            R.string.feature_recents_new_voice_message
                        } else {
                            R.string.feature_recents_voice_message
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                rememberTimeOfDay(message.receivedAt.toEpochMilliseconds()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AudioClipPlayer(
            location = message.location,
            durationMillis = message.duration.inWholeMilliseconds,
            playLabel = stringResource(R.string.feature_recents_play_voice_message),
            pauseLabel = stringResource(R.string.feature_recents_pause_voice_message),
            unavailableLabel = stringResource(R.string.feature_recents_recording_unavailable),
            positionLabel = stringResource(R.string.feature_recents_recording_position),
            onPlay = onPlay,
            modifier = Modifier.padding(start = 58.dp),
        )
    }
}

@Composable
private fun FilterButton(selected: RecentsFilter, voicemail: Boolean, onSelect: (RecentsFilter) -> Unit) {
    val filters = RecentsFilter.entries.filter { voicemail || it != RecentsFilter.Voicemail }
    MoreMenuButton(
        contentDescription = stringResource(R.string.feature_recents_filter),
        icon = ParloIcons.FunnelSimple,
        tint = if (selected != RecentsFilter.All) MaterialTheme.colorScheme.primary else Color.Unspecified,
        entries = filters.map { filter ->
            MenuEntry(stringResource(filter.label()), selected = filter == selected, onClick = { onSelect(filter) })
        },
    )
}

/** A small chip saying which calls are shown, with a cross that shows all calls again. */
@Composable
private fun ActiveFilter(filter: RecentsFilter, onClear: () -> Unit) {
    Row(Modifier.padding(start = 20.dp, top = 4.dp, bottom = 4.dp)) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .pressable(onClick = onClear, pressedScale = PressScale.Button)
                .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AnimatedContent(targetState = filter, label = "filter") { shown ->
                Text(
                    stringResource(shown.label()),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Icon(
                ParloIcons.X,
                contentDescription = stringResource(R.string.feature_recents_filter_clear),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

private fun RecentsFilter.label(): Int = when (this) {
    RecentsFilter.All -> R.string.feature_recents_filter_all
    RecentsFilter.Missed -> R.string.feature_recents_filter_missed
    RecentsFilter.Voicemail -> R.string.feature_recents_filter_voicemail
    RecentsFilter.Incoming -> R.string.feature_recents_filter_incoming
    RecentsFilter.Outgoing -> R.string.feature_recents_filter_outgoing
}

@Composable
private fun RecentsMenu(onRecordings: (() -> Unit)?, onSettings: () -> Unit) {
    MoreMenuButton(
        contentDescription = stringResource(R.string.feature_recents_more),
        entries = listOfNotNull(
            onRecordings?.let { MenuEntry(stringResource(R.string.feature_recents_recordings), onClick = it) },
            MenuEntry(stringResource(R.string.feature_recents_settings), onClick = onSettings),
        ),
    )
}
