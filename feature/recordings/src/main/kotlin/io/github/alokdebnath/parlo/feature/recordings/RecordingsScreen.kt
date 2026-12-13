package io.github.alokdebnath.parlo.feature.recordings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.LaunchedEffect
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
    var asking by rememberSaveable { mutableStateOf(false) }
    val notDeleted = stringResource(R.string.feature_recordings_kept)
    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        asking = false
        scope.launch {
            val deleted = viewModel.onConsent(result.resultCode == Activity.RESULT_OK)
            messenger.show(
                if (deleted) resources.getQuantityString(R.plurals.feature_recordings_deleted, 1, 1) else notDeleted,
            )
        }
    }
    LaunchedEffect(consent, asking) {
        val next = consent ?: return@LaunchedEffect
        if (!asking) {
            asking = true
            consentLauncher.launch(IntentSenderRequest.Builder(next.intentSender).build())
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
                val last = section.recordings.size - 1
                section.recordings.forEachIndexed { index, recording ->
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
                                onShare = { share(context, listOf(recording), messenger, cantShare) },
                                onDelete = {
                                    deleteCount = 1
                                    pendingDelete = listOf(recording.id)
                                    confirmDelete = true
                                },
                            )
                            if (index < last) RowDivider(start = RECORDING_TEXT_START)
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
                    onClick = { share(context, state.shown.filter { it.id in state.selected }, messenger, cantShare) },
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
    val title = recording.contactName ?: recording.phoneNumber
    Column(
        Modifier
            .fillMaxWidth()
            .pressable(
                onClick = onClick,
                onLongClick = onLongClick,
                role = if (selecting) Role.Checkbox else Role.Button,
                pressedScale = PressScale.Row,
                highlight = true,
            )
            .semantics {
                if (selecting) this.selected = selected
            },
    ) {
        Row(
            Modifier.padding(start = RECORDING_ROW_START, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RECORDING_ROW_GAP),
        ) {
            SelectableLeading(selecting = selecting, selected = selected, size = RECORDING_AVATAR_SIZE) {
                Avatar(name = recording.contactName, size = RECORDING_AVATAR_SIZE)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = ParloThemeExtras.typography.listTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        recording.direction.icon,
                        contentDescription = recording.direction.callKind(),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        stringResource(
                            R.string.feature_recordings_time_and_length,
                            rememberTimeOfDay(recording.startedAt.toEpochMilliseconds()),
                            formatElapsed(recording.duration.inWholeSeconds),
                        ),
                        style = ParloThemeExtras.typography.listCaption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
            AnimatedVisibility(
                visible = !expanded && !selecting,
                enter = fadeIn(ParloMotion.standard()),
                exit = fadeOut(ParloMotion.standard()),
            ) {
                ClipPlayButton(
                    location = recording.location,
                    durationMillis = recording.duration.inWholeMilliseconds,
                    idleIcon = ParloIcons.Microphone,
                    playLabel = stringResource(R.string.feature_recordings_play),
                    pauseLabel = stringResource(R.string.feature_recordings_pause),
                    unavailableLabel = stringResource(R.string.feature_recordings_unavailable),
                    idleTint = MaterialTheme.colorScheme.onSurface,
                    container = MaterialTheme.colorScheme.raisedOn(Backdrop.Card),
                )
            }
        }
        // Expanded: the full player with its waveform, and what you can do with the clip.
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
        ) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                AudioClipPlayer(
                    location = recording.location,
                    durationMillis = recording.duration.inWholeMilliseconds,
                    playLabel = stringResource(R.string.feature_recordings_play),
                    pauseLabel = stringResource(R.string.feature_recordings_pause),
                    unavailableLabel = stringResource(R.string.feature_recordings_unavailable),
                    positionLabel = stringResource(R.string.feature_recordings_position),
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    if (recording.phoneNumber.isNotEmpty()) {
                        ParloIconButton(
                            ParloIcons.PhoneFill,
                            contentDescription = stringResource(R.string.feature_recordings_call),
                            onClick = onCall,
                            tint = ParloGreen,
                            container = MaterialTheme.colorScheme.raisedOn(Backdrop.Card),
                        )
                    }
                    ParloIconButton(
                        ParloIcons.ShareNetwork,
                        contentDescription = stringResource(R.string.feature_recordings_share),
                        onClick = onShare,
                        container = MaterialTheme.colorScheme.raisedOn(Backdrop.Card),
                    )
                    ParloIconButton(
                        ParloIcons.Trash,
                        contentDescription = stringResource(R.string.feature_recordings_delete),
                        onClick = onDelete,
                        tint = MaterialTheme.colorScheme.error,
                        container = MaterialTheme.colorScheme.raisedOn(Backdrop.Card),
                    )
                }
            }
        }
    }
}

/** Shares the clips that are in shared storage (content URIs); paths can't be shared. */
private fun share(context: Context, recordings: List<Recording>, messenger: Messenger, cantShare: String) {
    val uris = recordings.map { it.location }.filter { it.startsWith("content://") }.map(Uri::parse)
    if (uris.isEmpty()) {
        messenger.show(cantShare)
        return
    }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }.setType("audio/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The read grant travels with the clip data, so every target the chooser offers can open it.
    intent.clipData =
        ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    try {
        context.startActivity(Intent.createChooser(intent, null))
    } catch (_: ActivityNotFoundException) {
        messenger.show(cantShare)
    }
}

private val RECORDING_ROW_START = 16.dp
private val RECORDING_AVATAR_SIZE = 44.dp
private val RECORDING_ROW_GAP = 16.dp

/** Where a recording's text starts: the divider under a row begins here. */
private val RECORDING_TEXT_START = RECORDING_ROW_START + RECORDING_AVATAR_SIZE + RECORDING_ROW_GAP
