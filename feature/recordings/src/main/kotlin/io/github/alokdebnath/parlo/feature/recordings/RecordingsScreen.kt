package io.github.alokdebnath.parlo.feature.recordings

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.AudioClipPlayer
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.BottomAction
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.ClipPlayButton
import io.github.alokdebnath.parlo.core.designsystem.component.DeleteConsentEffect
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.Messenger
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.component.SearchableActions
import io.github.alokdebnath.parlo.core.designsystem.component.SelectableLeading
import io.github.alokdebnath.parlo.core.designsystem.component.SelectionBars
import io.github.alokdebnath.parlo.core.designsystem.component.callKind
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.icon
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.component.skeletonCard
import io.github.alokdebnath.parlo.core.designsystem.component.stickySection
import io.github.alokdebnath.parlo.core.designsystem.format.formatElapsed
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDayLabel
import io.github.alokdebnath.parlo.core.designsystem.format.rememberTimeOfDay
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import io.github.alokdebnath.parlo.core.model.Recording
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object RecordingsKey : NavKey

/**
 * Every call recording, by day: tap one to play it with its waveform, long-press to select
 * several to share or delete.
 */
@Composable
fun RecordingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RecordingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val messenger = rememberMessenger()
    val cantShare = stringResource(R.string.feature_recordings_cant_share)
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var deleteCount by rememberSaveable { mutableIntStateOf(0) }
    // The recordings a delete is about, held while its question is open (and across rotation).
    var pendingDelete by rememberSaveable { mutableStateOf(listOf<Long>()) }
    // Clips from an earlier install: Android asks the user about each, then it's deleted.
    val consent by viewModel.consent.collectAsStateWithLifecycle()
    val notDeleted = stringResource(R.string.feature_recordings_kept)
    DeleteConsentEffect(consent?.intentSender) { granted ->
        scope.launch {
            val deleted = viewModel.onConsent(granted)
            messenger.show(
                if (deleted) resources.getQuantityString(R.plurals.feature_recordings_deleted, 1, 1) else notDeleted,
            )
        }
    }

    fun deleteNow(ids: Collection<Long>) {
        scope.launch {
            val outcome = viewModel.delete(ids)
            if (outcome.deleted > 0) {
                messenger.show(
                    resources.getQuantityString(
                        R.plurals.feature_recordings_deleted,
                        outcome.deleted,
                        outcome.deleted,
                    ),
                )
            }
            if (outcome.failed > 0) messenger.show(resources.getString(R.string.feature_recordings_delete_failed))
        }
    }

    Box(modifier.fillMaxSize()) {
        LargeHeaderList(
            title = stringResource(R.string.feature_recordings_title),
            subtitle = if (state.total > 0) {
                stringResource(
                    R.string.feature_recordings_summary_size,
                    pluralStringResource(R.plurals.feature_recordings_summary, state.total, state.total),
                    Formatter.formatShortFileSize(context, state.totalBytes),
                )
            } else {
                null
            },
            navigationIcon = { ParloBackButton(onBack) },
            actions = {
                AnimatedVisibility(
                    visible = !state.selecting && state.total > 0,
                    enter = fadeIn(ParloMotion.standard()),
                    exit = fadeOut(ParloMotion.standard()),
                ) {
                    Row {
                        SearchableActions(
                            searching = state.searching,
                            query = state.query,
                            onQueryChange = viewModel::setQuery,
                            onClose = { viewModel.setSearching(false) },
                            hint = stringResource(R.string.feature_recordings_search_hint),
                            closeLabel = stringResource(R.string.feature_recordings_close),
                        ) {
                            ParloIconButton(
                                ParloIcons.MagnifyingGlass,
                                contentDescription = stringResource(R.string.feature_recordings_search),
                                onClick = { viewModel.setSearching(true) },
                            )
                        }
                    }
                }
            },
        ) {
            if (state.loading) skeletonCard(key = "loading")
            if (!state.loading && state.sections.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    EmptyState(
                        icon = ParloIcons.Waveform,
                        title = stringResource(
                            if (state.total == 0) {
                                R.string.feature_recordings_empty_title
                            } else {
                                R.string.feature_recordings_no_matches
                            },
                        ),
                        message = if (state.total == 0) {
                            stringResource(R.string.feature_recordings_empty_message)
                        } else {
                            null
                        },
                        modifier = Modifier.animateItem().padding(top = 32.dp),
                    )
                }
            }
            state.sections.forEach { section ->
                stickySection(key = "day-${section.day}") { rememberDayLabel(section.day) }
                val last = section.items.size - 1
                section.items.forEachIndexed { index, recording ->
                    item(key = recording.id, contentType = if (index == last) CARD_END else "recording") {
                        Column(
                            Modifier
                                .animateItem()
                                .groupedItem(roundTop = index == 0, roundBottom = index == last),
                        ) {
                            RecordingRow(
                                recording = recording,
                                expanded = state.expandedId == recording.id && !state.selecting,
                                selecting = state.selecting,
                                selected = recording.id in state.selected,
                                onClick = {
                                    if (state.selecting) {
                                        viewModel.toggleSelected(recording.id)
                                    } else {
                                        viewModel.toggleExpanded(recording.id)
                                    }
                                },
                                onLongClick = { viewModel.toggleSelected(recording.id) },
                                onCall = { viewModel.call(recording.phoneNumber) },
                                onShare = { shareClips(context, listOf(recording.location), messenger, cantShare) },
                                onDelete = {
                                    deleteCount = 1
                                    pendingDelete = listOf(recording.id)
                                    confirmDelete = true
                                },
                            )
                            if (index < last) RowDivider(start = CLIP_TEXT_START)
                        }
                    }
                }
            }
        }

        val count = state.selected.size
        SelectionBars(
            visible = state.selecting,
            title = pluralStringResource(R.plurals.feature_recordings_selected, count, count),
            allSelected = count > 0 && count == state.shown.size,
            onToggleAll = { if (count == state.shown.size) viewModel.clearSelection() else viewModel.selectAll() },
            onCancel = viewModel::clearSelection,
            actions = listOf(
                BottomAction(
                    ParloIcons.ShareNetwork,
                    stringResource(R.string.feature_recordings_share),
                    onClick = {
                        shareClips(
                            context,
                            state.shown.filter { it.id in state.selected }.map(Recording::location),
                            messenger,
                            cantShare,
                        )
                    },
                    enabled = count > 0,
                ),
                BottomAction(
                    ParloIcons.Trash,
                    stringResource(R.string.feature_recordings_delete),
                    onClick = {
                        deleteCount = count
                        pendingDelete = state.selected.toList()
                        confirmDelete = true
                    },
                    enabled = count > 0,
                    color = MaterialTheme.colorScheme.error,
                ),
            ),
        )
    }

    ParloDialog(
        visible = confirmDelete,
        onDismiss = { confirmDelete = false },
        text = pluralStringResource(R.plurals.feature_recordings_delete_confirm, deleteCount, deleteCount),
        confirmLabel = stringResource(R.string.feature_recordings_delete),
        onConfirm = { deleteNow(pendingDelete) },
        destructive = true,
    )
}

@Composable
private fun RecordingRow(
    recording: Recording,
    expanded: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCall: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    ClipRow(
        title = recording.contactName ?: recording.phoneNumber,
        avatarName = recording.contactName,
        caption = stringResource(
            R.string.feature_recordings_time_and_length,
            rememberTimeOfDay(recording.startedAt.toEpochMilliseconds()),
            formatElapsed(recording.duration.inWholeSeconds),
        ),
        captionIcon = recording.direction.icon,
        captionIconLabel = recording.direction.callKind(),
        clip = ClipSource(recording.location, recording.duration.inWholeMilliseconds, ParloIcons.Microphone),
        labels = ClipLabels(
            play = stringResource(R.string.feature_recordings_play),
            pause = stringResource(R.string.feature_recordings_pause),
            unavailable = stringResource(R.string.feature_recordings_unavailable),
        ),
        expanded = expanded,
        selecting = selecting,
        selected = selected,
        onClick = onClick,
        onLongClick = onLongClick,
    ) {
        if (recording.phoneNumber.isNotEmpty()) {
            ClipAction(ParloIcons.PhoneFill, stringResource(R.string.feature_recordings_call), onCall, ParloGreen)
        }
        ClipAction(ParloIcons.ShareNetwork, stringResource(R.string.feature_recordings_share), onShare)
        ClipAction(
            ParloIcons.Trash,
            stringResource(R.string.feature_recordings_delete),
            onDelete,
            MaterialTheme.colorScheme.error,
        )
    }
}
