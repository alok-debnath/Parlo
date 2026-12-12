package io.github.alokdebnath.parlo.feature.recents

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.PillTabs
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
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
        actions = {
            IconButton(onClick = { viewModel.setSearching(true) }) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.feature_recents_search))
            }
            menu()
        },
    ) {
        item(key = "filters", contentType = "filters") {
            FilterRow(selected = state.filter, onSelect = viewModel::setFilter)
        }
        if (state.sections.isEmpty() && !state.loading) {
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
            section.groups.forEachIndexed { index, group ->
                item(key = group.key, contentType = "call") {
                    val number = group.latest.number
                    Box(Modifier.groupedItem(index, section.groups.size).animateItem()) {
                        RecentRow(
                            group = group,
                            name = state.names[number],
                            recordings = state.recordingsOf(group),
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
                    }
                    if (index < section.groups.size - 1) {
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
private fun FilterRow(selected: RecentsFilter, onSelect: (RecentsFilter) -> Unit) {
    val labels = RecentsFilter.entries.map { filter ->
        stringResource(
            when (filter) {
                RecentsFilter.All -> R.string.feature_recents_filter_all
                RecentsFilter.Missed -> R.string.feature_recents_filter_missed
                RecentsFilter.Incoming -> R.string.feature_recents_filter_incoming
                RecentsFilter.Outgoing -> R.string.feature_recents_filter_outgoing
            },
        )
    }
    PillTabs(
        options = labels,
        selected = selected.ordinal,
        onSelect = { onSelect(RecentsFilter.entries[it]) },
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
    )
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
            onRecordings?.let {
                MenuEntry(stringResource(R.string.feature_recents_recordings), Icons.Filled.GraphicEq, onClick = it)
            },
            MenuEntry(stringResource(R.string.feature_recents_export), Icons.Filled.IosShare, onClick = onExport),
            MenuEntry(
                stringResource(R.string.feature_recents_delete_all),
                Icons.Filled.Delete,
                destructive = true,
                onClick = onDeleteAll,
            ),
        ) +
            listOf(
                null,
                MenuEntry(
                    stringResource(R.string.feature_recents_settings),
                    Icons.Filled.Settings,
                    onClick = onSettings,
                ),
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
