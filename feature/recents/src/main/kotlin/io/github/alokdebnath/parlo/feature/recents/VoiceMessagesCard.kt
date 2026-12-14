package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.data.util.toLocalDate
import io.github.alokdebnath.parlo.core.designsystem.component.AudioClipPlayer
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDayLabel
import io.github.alokdebnath.parlo.core.designsystem.format.rememberTimeOfDay
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import io.github.alokdebnath.parlo.core.model.VoiceMessage

/**
 * Voice messages whose call is gone from the call log, kept out of the way: one tinted card that
 * stays a single line ("3 voice messages without a call", with a dot while any is unheard) until
 * tapped, then opens to the messages with a player each, a delete, and a way to see them all.
 * Which way it was left is remembered for the session only.
 */
@Composable
internal fun VoiceMessagesCard(
    messages: List<VoiceMessage>,
    callers: Map<String, Caller>,
    onPlay: (VoiceMessage) -> Unit,
    onDelete: (VoiceMessage) -> Unit,
    onSeeAll: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, ParloMotion.standard(), label = "chevron")
    val colors = MaterialTheme.colorScheme
    val expandedText = stringResource(R.string.feature_recents_voice_messages_expanded)
    val collapsedText = stringResource(R.string.feature_recents_voice_messages_collapsed)
    Column(
        modifier
            .fillMaxWidth()
            .animateContentSize(ParloMotion.standard())
            .background(colors.colorOf(Backdrop.Highlight)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .pressable(onClick = {
                    expanded = !expanded
                }, role = Role.Button, pressedScale = PressScale.Row, highlight = true)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(colors.raisedOn(Backdrop.Highlight)),
                Alignment.Center,
            ) {
                Icon(
                    ParloIcons.Voicemail,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    pluralStringResource(
                        R.plurals.feature_recents_voice_messages_unmatched,
                        messages.size,
                        messages.size,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                UnheardDot(visible = messages.any { it.isNew })
            }
            Icon(
                ParloIcons.CaretDown,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp).rotate(chevron),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
        ) {
            Column(Modifier.fillMaxWidth()) {
                messages.forEach { message ->
                    key(message.id) {
                        RowDivider()
                        MessageEntry(
                            message,
                            callers[message.phoneNumber]?.name ?: message.contactName,
                            onPlay = {
                                onPlay(message)
                            },
                            onDelete = { onDelete(message) },
                        )
                    }
                }
                if (onSeeAll != null) {
                    ParloButton(
                        text = stringResource(R.string.feature_recents_voice_messages_see_all),
                        onClick = onSeeAll,
                        style = ButtonStyle.Text,
                        modifier = Modifier.align(Alignment.End).padding(end = 8.dp, bottom = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageEntry(message: VoiceMessage, name: String?, onPlay: () -> Unit, onDelete: () -> Unit) {
    val millis = message.receivedAt.toEpochMilliseconds()
    Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        name ?: message.phoneNumber.ifEmpty { stringResource(R.string.feature_recents_unknown_caller) },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    UnheardDot(visible = message.isNew)
                }
                Text(
                    stringResource(
                        R.string.feature_recents_voice_message_when,
                        rememberDayLabel(millis.toLocalDate()),
                        rememberTimeOfDay(millis),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ParloIconButton(
                ParloIcons.Trash,
                contentDescription = stringResource(R.string.feature_recents_voice_message_delete),
                onClick = onDelete,
                tint = MaterialTheme.colorScheme.error,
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
            modifier = Modifier.padding(end = 8.dp),
            backdrop = Backdrop.Highlight,
        )
    }
}

@Composable
private fun UnheardDot(visible: Boolean) {
    val description = stringResource(R.string.feature_recents_voice_message_unheard)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(ParloMotion.standard()),
        exit = fadeOut(ParloMotion.standard()),
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .semantics { contentDescription = description },
        )
    }
}
