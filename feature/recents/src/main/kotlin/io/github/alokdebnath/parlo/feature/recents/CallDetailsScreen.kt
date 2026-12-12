package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.AudioClipPlayer
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.RoundAction
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.stickySection
import io.github.alokdebnath.parlo.core.designsystem.motion.SharedKeys
import io.github.alokdebnath.parlo.core.designsystem.motion.sharedTextAcrossScreens
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.isMissedKind
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import kotlinx.serialization.Serializable

@Serializable
data class CallDetailsKey(val number: String) : NavKey

@Composable
fun CallDetailsScreen(
    number: String,
    onBack: () -> Unit,
    onOpenContact: (Long) -> Unit,
    onAddContact: (String) -> Unit,
    viewModel: CallDetailsViewModel = hiltViewModel<CallDetailsViewModel, CallDetailsViewModel.Factory>(key = number) {
        it.create(number)
    },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val caller = state.caller
    val title = caller.name ?: number
    var confirmBlock by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    ConfirmDialog(
        visible = confirmBlock,
        text = stringResource(R.string.feature_recents_block_number_confirm, number),
        confirmLabel = stringResource(R.string.feature_recents_block),
        onConfirm = { viewModel.setBlocked(true) },
        onDismiss = { confirmBlock = false },
    )
    ConfirmDialog(
        visible = confirmDelete,
        text = stringResource(R.string.feature_recents_delete_history_confirm),
        onConfirm = viewModel::deleteHistory,
        onDismiss = { confirmDelete = false },
    )

    LargeHeaderList(
        title = title,
        subtitle = listOfNotNull(
            caller.numberLabel.takeIf { caller.name != null },
            number.takeIf { caller.name != null },
            stringResource(R.string.feature_recents_blocked).takeIf { state.blocked },
        ).joinToString("  ").ifEmpty { null },
        navigationIcon = {
            ParloIconButton(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.feature_recents_close),
                onClick = onBack,
            )
        },
        actions = {
            DetailsMenu(
                blocked = state.blocked,
                onBlock = { if (state.blocked) viewModel.setBlocked(false) else confirmBlock = true },
                onDeleteHistory = { confirmDelete = true },
            )
        },
    ) {
        item(key = "avatar") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Avatar(
                    name = caller.name,
                    photoUri = caller.photoUri,
                    size = 96.dp,
                    modifier = Modifier.sharedTextAcrossScreens(SharedKeys.avatar(number)),
                )
            }
        }
        item(key = "actions") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                RoundAction(
                    Icons.Filled.Call,
                    stringResource(R.string.feature_recents_call),
                    viewModel::call,
                    size = 56.dp,
                )
                RoundAction(
                    Icons.AutoMirrored.Filled.Message,
                    stringResource(R.string.feature_recents_message),
                    { ExternalActions.message(context, number) },
                    size = 56.dp,
                )
                if (caller.contactId != null) {
                    RoundAction(
                        Icons.Filled.Person,
                        stringResource(R.string.feature_recents_view_contact),
                        { onOpenContact(caller.contactId!!) },
                        size = 56.dp,
                    )
                } else {
                    RoundAction(
                        Icons.Filled.PersonAdd,
                        stringResource(R.string.feature_recents_add_contact),
                        { onAddContact(number) },
                        size = 56.dp,
                    )
                }
                RoundAction(
                    Icons.Filled.ContentCopy,
                    stringResource(R.string.feature_recents_copy_number),
                    { ExternalActions.copy(context, "number", number) },
                    size = 56.dp,
                )
            }
        }
        stickySection(key = "history-header") { stringResource(R.string.feature_recents_history) }
        val last = state.calls.size - 1
        state.calls.forEachIndexed { index, call ->
            item(key = call.id, contentType = if (index == last) CARD_END else "call") {
                Column(
                    Modifier
                        .animateItem()
                        .groupedItem(roundTop = index == 0, roundBottom = index == last),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 18.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        val missed = call.type.isMissedKind
                        val tint = call.type.tint()
                        Icon(
                            call.type.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                call.type.label(),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 23.sp),
                                fontWeight = if (missed) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (missed) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            Text(
                                dateAndTime(call.dateMillis),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = if (call.durationSeconds > 0) {
                                formatDuration(call.durationSeconds)
                            } else {
                                stringResource(R.string.feature_recents_duration_none)
                            },
                            style = ParloThemeExtras.typography.number,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    state.recordings[call.id].orEmpty().forEach { recording ->
                        AudioClipPlayer(
                            location = recording.location,
                            durationMillis = recording.duration.inWholeMilliseconds,
                            playLabel = stringResource(R.string.feature_recents_play_recording),
                            pauseLabel = stringResource(R.string.feature_recents_pause_recording),
                            modifier = Modifier.padding(start = 52.dp, end = 16.dp, bottom = 12.dp),
                        )
                    }
                    if (index < last) {
                        HorizontalDivider(
                            // From the text's start to just short of the card's edge, as in Recents.
                            Modifier.padding(start = 52.dp, end = 20.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        )
                    }
                }
            }
        }
        item(key = "bottom") { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun DetailsMenu(blocked: Boolean, onBlock: () -> Unit, onDeleteHistory: () -> Unit) {
    MoreMenuButton(
        contentDescription = stringResource(R.string.feature_recents_more),
        entries = listOf(
            MenuEntry(
                stringResource(if (blocked) R.string.feature_recents_unblock else R.string.feature_recents_block),
                onClick = onBlock,
            ),
            MenuEntry(
                stringResource(R.string.feature_recents_delete_history),
                destructive = true,
                onClick = onDeleteHistory,
            ),
        ),
    )
}
