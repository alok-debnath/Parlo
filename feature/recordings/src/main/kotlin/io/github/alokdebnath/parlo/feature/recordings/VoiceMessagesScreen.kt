package io.github.alokdebnath.parlo.feature.recordings

import android.text.format.Formatter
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.component.SelectableLeading
import io.github.alokdebnath.parlo.core.designsystem.component.SelectionBars
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.rememberDeviceAuth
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
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import kotlinx.serialization.Serializable

@Serializable
data object VoiceMessagesKey : NavKey

/**
 * Every voice message the call assistant took, by day: tap one to play it, long-press to select
 * several to share or delete. Deleting can be undone from the message that says it happened.
 */
@Composable
fun VoiceMessagesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VoiceMessagesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val messenger = rememberMessenger()
    val cantShare = stringResource(R.string.feature_recordings_voice_cant_share)
    val undoLabel = stringResource(R.string.feature_recordings_undo)
    val auth = rememberDeviceAuth()
    val authTitle = stringResource(R.string.feature_recordings_voice_delete_all_auth)
    var confirmDeleteAll by rememberSaveable { mutableStateOf(false) }

    // Every delete says so, with an Undo.
    fun announceDeleted(count: Int) = messenger.show(
        context.resources.getQuantityString(R.plurals.feature_recordings_voice_deleted, count, count),
        undoLabel,
        viewModel::undoDelete,
    )

    fun delete(ids: Collection<Long>) {
        viewModel.delete(ids)
        announceDeleted(ids.size)
    }

    // Messages that could not be deleted are listed again; Android may ask about ones from an earlier install.
    val consent by viewModel.consent.collectAsStateWithLifecycle(initialValue = null)
    DeleteConsentEffect(consent?.intentSender, viewModel::answerConsent)
    val failedText = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.deleteFailures.collect { count ->
            messenger.show(failedText.getQuantityString(R.plurals.feature_recordings_voice_delete_failed, count, count))
        }
    }

    Box(modifier.fillMaxSize()) {
        LargeHeaderList(
            title = stringResource(R.string.feature_recordings_voice_title),
            subtitle = if (state.total > 0) {
                stringResource(
                    R.string.feature_recordings_summary_size,
                    pluralStringResource(R.plurals.feature_recordings_voice_summary, state.total, state.total),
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
                    MoreMenuButton(
                        contentDescription = stringResource(R.string.feature_recordings_more),
                        entries = listOf(
                            MenuEntry(
                                stringResource(R.string.feature_recordings_voice_delete_all),
                                destructive = true,
                                onClick = { confirmDeleteAll = true },
                            ),
                        ),
                    )
                }
            },
        ) {
            if (state.loading) skeletonCard(key = "loading")
            if (!state.loading && state.sections.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    EmptyState(
                        icon = ParloIcons.Voicemail,
                        title = stringResource(R.string.feature_recordings_voice_empty_title),
                        message = stringResource(R.string.feature_recordings_voice_empty_message),
                        modifier = Modifier.animateItem().padding(top = 32.dp),
                    )
                }
            }
            state.sections.forEach { section ->
                stickySection(key = "day-${section.day}") { rememberDayLabel(section.day) }
                val last = section.items.size - 1
                section.items.forEachIndexed { index, message ->
                    item(key = message.id, contentType = if (index == last) CARD_END else "message") {
                        Column(
                            Modifier
                                .animateItem()
                                .groupedItem(roundTop = index == 0, roundBottom = index == last),
                        ) {
                            VoiceMessageRow(
                                message = message,
                                name = state.nameOf(message),
                                expanded = state.expandedId == message.id && !state.selecting,
                                selecting = state.selecting,
                                selected = message.id in state.selected,
                                onClick = {
                                    if (state.selecting) {
                                        viewModel.toggleSelected(message.id)
                                    } else {
                                        viewModel.toggleExpanded(message.id)
                                    }
                                },
                                onLongClick = { viewModel.toggleSelected(message.id) },
                                onPlay = { viewModel.markHeard(message) },
                                onCall = { viewModel.call(message.phoneNumber) },
                                onMessage = { ExternalActions.message(context, message.phoneNumber) },
                                onShare = { shareClips(context, listOf(message.location), messenger, cantShare) },
                                onDelete = { delete(listOf(message.id)) },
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
            allSelected = count > 0 && count == state.total,
            onToggleAll = { if (count == state.total) viewModel.clearSelection() else viewModel.selectAll() },
            onCancel = viewModel::clearSelection,
            actions = listOf(
                BottomAction(
                    ParloIcons.ShareNetwork,
                    stringResource(R.string.feature_recordings_share),
                    onClick = {
                        val picked = state.shown.filter { it.id in state.selected }.map(VoiceMessage::location)
                        shareClips(context, picked, messenger, cantShare)
                    },
                    enabled = count > 0,
                ),
                BottomAction(
                    ParloIcons.Trash,
                    stringResource(R.string.feature_recordings_delete),
                    onClick = { delete(state.selected.toList()) },
                    enabled = count > 0,
                    color = MaterialTheme.colorScheme.error,
                ),
            ),
        )
    }

    ParloDialog(
        visible = confirmDeleteAll,
        onDismiss = { confirmDeleteAll = false },
        title = stringResource(R.string.feature_recordings_voice_delete_all_title),
        text = stringResource(R.string.feature_recordings_voice_delete_all_message),
        confirmLabel = stringResource(R.string.feature_recordings_delete),
        destructive = true,
        // Clearing every message is a big step, so it also takes the phone's screen lock.
        onConfirm = {
            auth.confirm(authTitle) {
                val count = viewModel.deleteAll()
                if (count > 0) announceDeleted(count)
            }
        },
    )
}

@Composable
private fun VoiceMessageRow(
    message: VoiceMessage,
    name: String?,
    expanded: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlay: () -> Unit,
    onCall: () -> Unit,
    onMessage: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    ClipRow(
        title = name ?: message.phoneNumber.ifEmpty { stringResource(R.string.feature_recordings_voice_unknown) },
        avatarName = name,
        caption = stringResource(
            R.string.feature_recordings_time_and_length,
            rememberTimeOfDay(message.receivedAt.toEpochMilliseconds()),
            formatElapsed(message.duration.inWholeSeconds),
        ),
        clip = ClipSource(message.location, message.duration.inWholeMilliseconds, ParloIcons.Voicemail),
        labels = ClipLabels(
            play = stringResource(R.string.feature_recordings_voice_play),
            pause = stringResource(R.string.feature_recordings_voice_pause),
            unavailable = stringResource(R.string.feature_recordings_voice_unavailable),
        ),
        expanded = expanded,
        selecting = selecting,
        selected = selected,
        onClick = onClick,
        onLongClick = onLongClick,
        unheard = message.isNew,
        onPlay = onPlay,
    ) {
        if (message.phoneNumber.isNotEmpty()) {
            ClipAction(ParloIcons.PhoneFill, stringResource(R.string.feature_recordings_call), onCall, ParloGreen)
            ClipAction(ParloIcons.ChatCircleDotsFill, stringResource(R.string.feature_recordings_message), onMessage)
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
