package io.github.alokdebnath.parlo.feature.recents

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.HeroHeader
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.RoundAction
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.icon
import io.github.alokdebnath.parlo.core.designsystem.component.label
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.component.stickySection
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDateAndTime
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDuration
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.SharedKeys
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.sharedTextAcrossScreens
import io.github.alokdebnath.parlo.core.designsystem.theme.ActionBlue
import io.github.alokdebnath.parlo.core.designsystem.theme.ActionWhatsApp
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.isMissedKind
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import io.github.alokdebnath.parlo.core.telecom.WhatsApp
import io.github.alokdebnath.parlo.core.telecom.rememberWhatsAppFor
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
    val whatsApp = rememberWhatsAppFor(number)
    val title = caller.name ?: number
    var confirmBlock by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // The call whose recording or voice message is open; one at a time, like Recents.
    var expandedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val messenger = rememberMessenger()
    val copiedText = stringResource(R.string.feature_recents_number_copied)
    val copyLabel = stringResource(R.string.feature_recents_copy_number)

    ParloDialog(
        visible = confirmBlock,
        destructive = true,
        text = stringResource(R.string.feature_recents_block_number_confirm, number),
        confirmLabel = stringResource(R.string.feature_recents_block),
        onConfirm = { viewModel.setBlocked(true) },
        onDismiss = { confirmBlock = false },
    )
    ParloDialog(
        visible = confirmDelete,
        text = stringResource(R.string.feature_recents_delete_history_confirm),
        confirmLabel = stringResource(R.string.feature_recents_delete),
        destructive = true,
        onConfirm = viewModel::deleteHistory,
        onDismiss = { confirmDelete = false },
    )

    val subtitle = listOfNotNull(
        caller.numberLabel.takeIf { caller.name != null },
        number.takeIf { caller.name != null },
        stringResource(R.string.feature_recents_blocked).takeIf { state.blocked },
    ).joinToString("  ").ifEmpty { null }
    LargeHeaderList(
        title = title,
        hero = true,
        navigationIcon = {
            ParloBackButton(onBack)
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
            // The number copies on a long press, wherever it shows: the title when there's no name.
            val copyNumber = {
                ExternalActions.copy(context, "number", number)
                // Android 13+ confirms a copy itself; a second message would sit under its preview.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) messenger.show(copiedText)
            }
            HeroHeader(
                title = title,
                subtitle = subtitle,
                onTitleLongPress = copyNumber.takeIf { caller.name == null },
                onSubtitleLongPress = copyNumber.takeIf { caller.name != null },
                longPressLabel = copyLabel,
            ) {
                Avatar(
                    name = caller.name,
                    photoUri = caller.photoUri,
                    size = 112.dp,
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
                    ParloIcons.PhoneFill,
                    stringResource(R.string.feature_recents_call),
                    viewModel::call,
                    size = 56.dp,
                    contentColor = ParloGreen,
                )
                RoundAction(
                    ParloIcons.ChatCircleDotsFill,
                    stringResource(R.string.feature_recents_message),
                    { ExternalActions.message(context, number) },
                    size = 56.dp,
                    contentColor = ActionBlue,
                )
                AnimatedVisibility(
                    visible = whatsApp.isNotEmpty(),
                    enter = fadeIn(ParloMotion.standard()) + expandHorizontally(ParloMotion.standard()),
                    exit = fadeOut(ParloMotion.standard()) + shrinkHorizontally(ParloMotion.standard()),
                ) {
                    RoundAction(
                        ParloIcons.WhatsappLogoFill,
                        stringResource(R.string.feature_recents_whatsapp),
                        { WhatsApp.open(context, number, whatsApp.firstOrNull() ?: return@RoundAction) },
                        size = 56.dp,
                        contentColor = ActionWhatsApp,
                    )
                }
                if (caller.contactId != null) {
                    RoundAction(
                        ParloIcons.User,
                        stringResource(R.string.feature_recents_view_contact),
                        { onOpenContact(caller.contactId!!) },
                        size = 56.dp,
                    )
                } else {
                    RoundAction(
                        ParloIcons.UserPlus,
                        stringResource(R.string.feature_recents_add_contact),
                        { onAddContact(number) },
                        size = 56.dp,
                    )
                }
            }
        }
        stickySection(key = "history-header") { stringResource(R.string.feature_recents_history) }
        val last = state.calls.size - 1
        state.calls.forEachIndexed { index, call ->
            item(key = call.id, contentType = if (index == last) CARD_END else "call") {
                val recordings = state.recordings[call.id].orEmpty()
                val voiceMessages = state.voiceMessages[call.id].orEmpty()
                val hasClips = recordings.isNotEmpty() || voiceMessages.isNotEmpty()
                Column(
                    Modifier
                        .animateItem()
                        .groupedItem(roundTop = index == 0, roundBottom = index == last),
                ) {
                    Row(
                        modifier = Modifier
                            .then(
                                if (hasClips) {
                                    Modifier.pressable(
                                        onClick = { expandedId = if (expandedId == call.id) null else call.id },
                                        role = Role.Button,
                                        pressedScale = PressScale.Row,
                                        highlight = true,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .padding(start = DETAIL_ROW_START, end = 20.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        val missed = call.type.isMissedKind
                        val tint = call.type.tint()
                        Icon(
                            call.type.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(DETAIL_ICON_SIZE),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                call.type.label(),
                                style = ParloThemeExtras.typography.listTitle,
                                fontWeight = if (missed) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (missed) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            Text(
                                rememberDateAndTime(call.dateMillis),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (call.durationSeconds > 0) {
                                    rememberDuration(call.durationSeconds)
                                } else {
                                    stringResource(R.string.feature_recents_duration_none)
                                },
                                style = ParloThemeExtras.typography.number,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ClipMarks(recordings, voiceMessages)
                        }
                    }
                    // Tapping a call that has a recording or voice message opens its players here,
                    // as in Recents. Leaving the row (or the screen) disposes them, which stops playback.
                    AnimatedVisibility(
                        visible = hasClips && expandedId == call.id,
                        enter = expandVertically(ParloMotion.standard()) + fadeIn(),
                        exit = shrinkVertically(ParloMotion.standard()) + fadeOut(),
                    ) {
                        CallClipPlayers(
                            recordings = recordings,
                            voiceMessages = voiceMessages,
                            onPlayVoiceMessage = viewModel::markHeard,
                            modifier = Modifier.padding(start = DETAIL_TEXT_START, end = 16.dp, bottom = 12.dp),
                        )
                    }
                    // The note taken during the call, under its row.
                    CallNoteLine(
                        note = state.notes[call.id],
                        onSave = viewModel::saveNote,
                        onDelete = viewModel::deleteNote,
                        modifier = Modifier.padding(start = DETAIL_TEXT_START, end = 16.dp, bottom = 8.dp),
                    )
                    if (index < last) {
                        // From the text's start to just short of the card's edge, as in Recents.
                        RowDivider(start = DETAIL_TEXT_START)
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

private val DETAIL_ROW_START = 18.dp
private val DETAIL_ICON_SIZE = 18.dp

/** Where a call's text starts in the details list: the divider and recording player begin here. */
private val DETAIL_TEXT_START = DETAIL_ROW_START + DETAIL_ICON_SIZE + 16.dp
