package io.github.alokdebnath.parlo.feature.recents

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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.AudioClipPlayer
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.SwipeAction
import io.github.alokdebnath.parlo.core.designsystem.component.SwipeActionsRow
import io.github.alokdebnath.parlo.core.designsystem.component.shineRim
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.model.CallLogGroup
import io.github.alokdebnath.parlo.core.model.Recording
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import io.github.alokdebnath.parlo.core.model.isMissedKind

/**
 * One line of Recents: tap to expand with Call, Message and Details; swipe right to call and
 * left to message; long-press to start selecting.
 */
@Composable
internal fun RecentRow(
    group: CallLogGroup,
    name: String?,
    recordings: List<Recording>,
    voiceMessages: List<VoiceMessage>,
    onPlayVoiceMessage: (VoiceMessage) -> Unit,
    expanded: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCall: () -> Unit,
    onMessage: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val call = group.latest
    val hasNumber = call.number.isNotEmpty()
    val title = call.displayName(name)
    val missed = call.type.isMissedKind

    SwipeActionsRow(
        startAction = SwipeAction(Icons.Filled.Call, stringResource(R.string.feature_recents_call), ParloGreen, onCall)
            .takeIf { hasNumber },
        endAction = SwipeAction(
            Icons.AutoMirrored.Filled.Message,
            stringResource(R.string.feature_recents_message),
            MaterialTheme.colorScheme.primary,
            onMessage,
        ).takeIf { hasNumber },
        enabled = !selecting,
        modifier = modifier,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .pressable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    role = if (selecting) Role.Checkbox else Role.Button,
                    pressedScale = 0.985f,
                ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (selecting) {
                    Checkbox(checked = selected, onCheckedChange = null)
                } else {
                    Avatar(name = name ?: call.cachedName, photoUri = call.cachedPhotoUri, size = 44.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (group.count > 1) "$title (${group.count})" else title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            call.type.icon,
                            contentDescription = call.type.label(),
                            modifier = Modifier.size(14.dp),
                            tint = if (missed) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        val detail = listOfNotNull(
                            call.account?.label,
                            if (name != null ||
                                call.cachedName != null
                            ) {
                                call.cachedNumberLabel ?: call.number
                            } else {
                                call.location
                            },
                        ).joinToString("  ")
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (voiceMessages.isNotEmpty()) {
                    val unheard = voiceMessages.any { it.isNew }
                    Icon(
                        Icons.Filled.Voicemail,
                        contentDescription = stringResource(
                            if (unheard) {
                                R.string.feature_recents_new_voice_message
                            } else {
                                R.string.feature_recents_voice_message
                            },
                        ),
                        tint = if (unheard) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (recordings.isNotEmpty()) {
                    Icon(
                        Icons.Filled.GraphicEq,
                        contentDescription = stringResource(R.string.feature_recents_has_recording),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = timeOfDay(call.dateMillis),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(
                visible = expanded && !selecting,
                enter = expandVertically(ParloMotion.standard()) + fadeIn(),
                exit = shrinkVertically(ParloMotion.standard()) + fadeOut(),
            ) {
                // Indented under the name, so the expanded part reads as part of this call.
                Column(
                    modifier = Modifier.padding(start = 74.dp, end = 16.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    voiceMessages.forEach { message ->
                        key("vm", message.id) {
                            AudioClipPlayer(
                                path = message.filePath,
                                durationMillis = message.duration.inWholeMilliseconds,
                                playLabel = stringResource(R.string.feature_recents_play_voice_message),
                                pauseLabel = stringResource(R.string.feature_recents_pause_voice_message),
                                unavailableLabel = stringResource(R.string.feature_recents_recording_unavailable),
                                positionLabel = stringResource(R.string.feature_recents_recording_position),
                                onPlay = { onPlayVoiceMessage(message) },
                            )
                        }
                    }
                    recordings.forEach { recording ->
                        key("rec", recording.id) {
                            AudioClipPlayer(
                                path = recording.filePath,
                                durationMillis = recording.duration.inWholeMilliseconds,
                                playLabel = stringResource(R.string.feature_recents_play_recording),
                                pauseLabel = stringResource(R.string.feature_recents_pause_recording),
                                unavailableLabel = stringResource(R.string.feature_recents_recording_unavailable),
                                positionLabel = stringResource(R.string.feature_recents_recording_position),
                            )
                        }
                    }
                    // One UI's expanded row: coloured icon actions, evenly spaced.
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        if (hasNumber) {
                            ExpandedAction(
                                Icons.Filled.Call,
                                stringResource(R.string.feature_recents_call),
                                onCall,
                                ParloGreen,
                            )
                            ExpandedAction(
                                Icons.AutoMirrored.Filled.Message,
                                stringResource(R.string.feature_recents_message),
                                onMessage,
                                MaterialTheme.colorScheme.primary,
                            )
                        }
                        ExpandedAction(
                            Icons.Filled.Info,
                            stringResource(R.string.feature_recents_details),
                            onDetails,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** A squircle icon button under an expanded call, tinted with its action's colour. */
@Composable
private fun ExpandedAction(icon: ImageVector, label: String, onClick: () -> Unit, color: Color) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(color.copy(alpha = 0.12f))
            .shineRim(RoundedCornerShape(18.dp), strength = 0.6f)
            .pressable(onClick = onClick, pressedScale = 0.9f)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
    }
}
