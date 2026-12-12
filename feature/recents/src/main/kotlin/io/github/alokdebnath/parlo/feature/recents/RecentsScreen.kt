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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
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
    viewModel: RecentsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDeleteAll by rememberSaveable { mutableStateOf(false) }
    var confirmDeleteSelected by rememberSaveable { mutableStateOf(false) }
    var confirmBlockSelected by rememberSaveable { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val exportedText = stringResource(R.string.feature_recents_exported)
    val exportFailedText = stringResource(R.string.feature_recents_export_failed)

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermission()
        viewModel.onShown()
        onPauseOrDispose {}
    }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refreshPermission()
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch { message = if (viewModel.export(uri)) exportedText else exportFailedText }
        }
    }

    Box(modifier.fillMaxSize()) {
        when {
            !state.hasPermission -> EmptyState(
                icon = Icons.Filled.History,
                title = stringResource(R.string.feature_recents_permission_title),
                message = stringResource(R.string.feature_recents_permission_message),
                action = {
                    Button(onClick = {
                        permissionRequest.launch(
                            arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS),
                        )
                    }) { Text(stringResource(R.string.feature_recents_permission_action)) }
                },
            )

            else -> RecentsList(
                state = state,
                viewModel = viewModel,
                onOpenDetails = onOpenDetails,
                menu = {
                    RecentsMenu(
                        onRecordings = onOpenRecordings,
                        onExport = { exporter.launch("call-history.csv") },
                        onDeleteAll = { confirmDeleteAll = true },
                        onSettings = onOpenSettings,
                    )
                },
            )
        }

        if (state.selecting) {
            SelectionBar(
                count = state.selected.size,
                allSelected = state.selected.size == state.allGroups.size,
                onSelectAll = viewModel::selectAll,
                onClear = viewModel::clearSelection,
                onDelete = { confirmDeleteSelected = true },
                onBlock = { confirmBlockSelected = true },
            )
        }
        if (state.searching) {
            SearchBar(query = state.query, onQueryChange = viewModel::setQuery, onClose = {
                viewModel.setSearching(false)
            })
        }
    }

    if (confirmDeleteAll) {
        ConfirmDialog(
            text = stringResource(R.string.feature_recents_delete_all_confirm),
            onConfirm = viewModel::deleteAll,
            onDismiss = { confirmDeleteAll = false },
        )
    }
    if (confirmDeleteSelected) {
        ConfirmDialog(
            text = pluralStringResource(
                R.plurals.feature_recents_delete_confirm,
                state.selected.size,
                state.selected.size,
            ),
            onConfirm = viewModel::deleteSelected,
            onDismiss = { confirmDeleteSelected = false },
        )
    }
    if (confirmBlockSelected) {
        val resources = LocalResources.current
        ConfirmDialog(
            text = pluralStringResource(
                R.plurals.feature_recents_block_confirm,
                state.selected.size,
                state.selected.size,
            ),
            confirmLabel = stringResource(R.string.feature_recents_block),
            onConfirm = {
                scope.launch {
                    val count = viewModel.blockSelected()
                    message = resources.getQuantityString(R.plurals.feature_recents_blocked_count, count, count)
                }
            },
            onDismiss = { confirmBlockSelected = false },
        )
    }
    message?.let { text ->
        LaunchedEffect(text) {
            android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
            message = null
        }
    }
}

@Composable
private fun RecentsList(
    state: RecentsUiState,
    viewModel: RecentsViewModel,
    onOpenDetails: (String) -> Unit,
    menu: @Composable () -> Unit,
) {
    val context = LocalContext.current
    LargeHeaderList(
        title = stringResource(R.string.feature_recents_title),
        subtitle = state.newMissed.takeIf { it > 0 }?.let {
            pluralStringResource(R.plurals.feature_recents_new_missed, it, it)
        },
        actions = {
            FilterButton(selected = state.filter, voicemail = state.voicemailSupported, onSelect = viewModel::setFilter)
            IconButton(onClick = { viewModel.setSearching(true) }) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.feature_recents_search))
            }
            menu()
        },
    ) {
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
            item(key = "vm-header", contentType = "day") {
                SectionHeader(stringResource(R.string.feature_recents_voice_messages))
            }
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
        if (state.sections.isEmpty() && state.unmatchedVoiceMessages.isEmpty() && !state.loading) {
            item(key = "empty", contentType = "empty") {
                EmptyState(
                    icon = Icons.Filled.History,
                    title = if (state.isEmpty) {
                        stringResource(R.string.feature_recents_empty_title)
                    } else {
                        stringResource(R.string.feature_recents_no_matches)
                    },
                    message = if (state.isEmpty) stringResource(R.string.feature_recents_empty_message) else "",
                    modifier = Modifier.padding(top = 32.dp),
                )
            }
        }
        state.sections.forEach { section ->
            item(key = "day-${section.day}", contentType = "day") {
                SectionHeader(dayLabel(section.day))
            }
            // The expanded call lifts out of its day's card into a card of its own, as on One UI.
            val open = if (state.selecting) -1 else section.groups.indexOfFirst { it.key == state.expandedKey }
            val last = section.groups.size - 1
            section.groups.forEachIndexed { index, group ->
                item(key = group.key, contentType = "call") {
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
                            name = state.names[number],
                            recordings = state.recordingsOf(group),
                            voiceMessages = state.voiceMessagesOf(group),
                            onPlayVoiceMessage = viewModel::markHeard,
                            expanded = state.expandedKey == group.key,
                            selecting = state.selecting,
                            selected = group.key in state.selected,
                            onClick = {
                                if (state.selecting) {
                                    viewModel.toggleSelected(
                                        group,
                                    )
                                } else {
                                    viewModel.toggleExpanded(group)
                                }
                            },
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
                            HorizontalDivider(
                                // From the name's start to just short of the card's edge, as One UI.
                                modifier = Modifier.padding(start = 58.dp, end = 20.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            )
                        }
                    }
                }
            }
        }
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
                timeOfDay(message.receivedAt.toEpochMilliseconds()),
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
        icon = Icons.Filled.FilterList,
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
                .pressable(onClick = onClear, pressedScale = 0.95f)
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
                Icons.Filled.Close,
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
private fun RecentsMenu(
    onRecordings: (() -> Unit)?,
    onExport: () -> Unit,
    onDeleteAll: () -> Unit,
    onSettings: () -> Unit,
) {
    MoreMenuButton(
        contentDescription = stringResource(R.string.feature_recents_more),
        entries = listOfNotNull(
            onRecordings?.let { MenuEntry(stringResource(R.string.feature_recents_recordings), onClick = it) },
            MenuEntry(stringResource(R.string.feature_recents_export), onClick = onExport),
            MenuEntry(stringResource(R.string.feature_recents_delete_all), destructive = true, onClick = onDeleteAll),
            MenuEntry(stringResource(R.string.feature_recents_settings), onClick = onSettings),
        ),
    )
}

@Composable
private fun SelectionBar(
    count: Int,
    allSelected: Boolean,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    onBlock: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = allSelected, onCheckedChange = { if (it) onSelectAll() else onClear() })
                Text(
                    text = pluralStringResource(R.plurals.feature_recents_selected, count, count),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClear) { Text(stringResource(R.string.feature_recents_cancel)) }
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
            Row(
                Modifier.navigationBarsPadding().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TextButton(onClick = onBlock) {
                    Icon(Icons.Filled.Block, contentDescription = null)
                    Text(stringResource(R.string.feature_recents_block), modifier = Modifier.padding(start = 8.dp))
                }
                TextButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Text(stringResource(R.string.feature_recents_delete), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun SearchBar(query: String, onQueryChange: (String) -> Unit, onClose: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.feature_recents_close),
                )
            }
            TextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(R.string.feature_recents_search_hint)) },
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

@Composable
internal fun ConfirmDialog(
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = stringResource(R.string.feature_recents_delete),
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_recents_cancel)) } },
    )
}
