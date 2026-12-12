package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.component.AudioClipPlayer
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ClipPlayButton
import io.github.alokdebnath.parlo.core.designsystem.component.SwipeAction
import io.github.alokdebnath.parlo.core.designsystem.component.SwipeActionsRow
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.SharedKeys
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.sharedTextAcrossScreens
import io.github.alokdebnath.parlo.core.designsystem.theme.ActionBlue
import io.github.alokdebnath.parlo.core.designsystem.theme.ActionGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallLogGroup
import io.github.alokdebnath.parlo.core.model.CallType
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
                    highlight = true,
                ),
        ) {
            // The row's own pieces (direction icon, name, number, time) move and resize into the
            // expanded layout instead of being swapped for it; only new pieces fade in.
            SharedTransitionLayout {
                AnimatedContent(
                    targetState = expanded && !selecting,
                    transitionSpec = {
                        fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) using
                            SizeTransform(clip = false) { _, _ -> ParloMotion.standard() }
                    },
                    label = "row header",
                ) { open ->
                    val morph = RowMorph(this@SharedTransitionLayout, this)
                    if (open) {
                        ExpandedHeader(
                            call = call,
                            title = title,
                            name = name,
                            recordings = recordings,
                            morph = morph,
                        )
                    } else {
                        Row(
                            modifier = Modifier.padding(start = 18.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            // One UI leads with the call's direction, not a picture: quicker to scan.
                            // Entering selection, the call's icon turns into its checkbox and back.
                            AnimatedContent(
                                targetState = selecting,
                                transitionSpec = {
                                    (
                                        fadeIn(
                                            ParloMotion.standard(),
                                        ) + scaleIn(ParloMotion.bouncy(), initialScale = 0.6f)
                                        )
                                        .togetherWith(
                                            fadeOut(ParloMotion.standard()) +
                                                scaleOut(ParloMotion.standard(), targetScale = 0.6f),
                                        )
                                },
                                modifier = Modifier.size(22.dp),
                                contentAlignment = Alignment.Center,
                                label = "leading",
                            ) { choosing ->
                                if (choosing) {
                                    Checkbox(checked = selected, onCheckedChange = null)
                                } else {
                                    Icon(
                                        call.type.icon,
                                        contentDescription = call.type.label(),
                                        modifier = Modifier.morph(morph, MorphKey.Icon).size(18.dp),
                                        tint = call.type.tint(),
                                    )
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                // The name alone is the shared piece, so it grows into the expanded title
                                // as the same text; the count beside it just fades. TalkBack reads both
                                // as one.
                                Row(Modifier.semantics(mergeDescendants = true) {}) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = 17.sp,
                                            lineHeight = 23.sp,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false).morph(morph, MorphKey.Title),
                                    )
                                    if (group.count > 1) {
                                        Text(
                                            text = " (${group.count})",
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = 17.sp,
                                                lineHeight = 23.sp,
                                            ),
                                            maxLines = 1,
                                        )
                                    }
                                }
                                val detail = listOfNotNull(
                                    call.account?.label,
                                    if (name != null || call.cachedName != null) {
                                        call.cachedNumberLabel ?: call.number
                                    } else {
                                        call.location
                                    },
                                ).joinToString("  ")
                                if (detail.isNotEmpty()) {
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.morph(morph, MorphKey.Detail),
                                    )
                                }
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = timeOfDay(call.dateMillis),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    modifier = Modifier.morph(morph, MorphKey.Time),
                                    fontWeight = if (missed) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (missed) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                // Small status marks under the time, as One UI shows them.
                                if (recordings.isNotEmpty() || voiceMessages.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                                tint = if (unheard) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        if (recordings.isNotEmpty()) {
                                            Icon(
                                                Icons.Filled.Mic,
                                                contentDescription = stringResource(
                                                    R.string.feature_recents_has_recording,
                                                ),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = expanded && !selecting,
                enter = expandVertically(ParloMotion.standard()) + fadeIn(),
                exit = shrinkVertically(ParloMotion.standard()) + fadeOut(),
            ) {
                Column(
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    voiceMessages.forEach { message ->
                        key("vm", message.id) {
                            AudioClipPlayer(
                                location = message.location,
                                durationMillis = message.duration.inWholeMilliseconds,
                                playLabel = stringResource(R.string.feature_recents_play_voice_message),
                                pauseLabel = stringResource(R.string.feature_recents_pause_voice_message),
                                unavailableLabel = stringResource(R.string.feature_recents_recording_unavailable),
                                positionLabel = stringResource(R.string.feature_recents_recording_position),
                                onPlay = { onPlayVoiceMessage(message) },
                            )
                        }
                    }
                    // One UI's expanded call: round grey buttons with coloured icons.
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        if (hasNumber) {
                            ExpandedAction(
                                Icons.Rounded.Call,
                                stringResource(R.string.feature_recents_call),
                                onCall,
                                ActionGreen,
                            )
                            ExpandedAction(
                                Icons.Rounded.ChatBubble,
                                stringResource(R.string.feature_recents_message),
                                onMessage,
                                ActionBlue,
                            )
                        }
                        ExpandedAction(
                            Icons.AutoMirrored.Rounded.List,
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

/**
 * The top of an expanded call, as One UI lays it out: the name large, the number with its
 * label, the contact's picture on the right, then what kind of call it was and how long, in the
 * call type's colour, with the recording as a mic icon that plays it, and the time.
 */
@Composable
private fun ExpandedHeader(
    call: CallLogEntry,
    title: String,
    name: String?,
    recordings: List<Recording>,
    morph: RowMorph,
) {
    val typeColor = call.type.tint()
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 20.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp),
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.morph(morph, MorphKey.Title),
            )
            val numberLine = if (name != null || call.cachedName != null) {
                listOfNotNull(call.cachedNumberLabel, call.number.ifEmpty { null }).joinToString(" ")
            } else {
                call.location
            }
            if (!numberLine.isNullOrEmpty()) {
                Text(
                    numberLine,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp).morph(morph, MorphKey.Detail),
                )
            }
            Row(
                modifier = Modifier.padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    call.type.icon,
                    contentDescription = null,
                    tint = typeColor,
                    modifier = Modifier.morph(morph, MorphKey.Icon).size(16.dp),
                )
                val kind = call.type.callKind()
                Text(
                    if (call.durationSeconds > 0) "$kind, ${formatDuration(call.durationSeconds)}" else kind,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    color = typeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            Text(
                timeOfDay(call.dateMillis),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.morph(morph, MorphKey.Time),
            )
        }
        // The picture, and under it the call's recordings as small round play buttons.
        Column(horizontalAlignment = Alignment.End) {
            Avatar(
                name = name ?: call.cachedName,
                photoUri = call.cachedPhotoUri,
                size = 60.dp,
                // Flies into the call details' large picture when Details opens.
                modifier = Modifier.sharedTextAcrossScreens(SharedKeys.avatar(call.number)),
            )
            if (recordings.isNotEmpty()) {
                // Two per line at most, so several recordings wrap instead of crowding the name.
                FlowRow(Modifier.padding(top = 10.dp).widthIn(max = 96.dp), maxItemsInEachRow = 2) {
                    recordings.forEach { recording ->
                        key(recording.id) {
                            ClipPlayButton(
                                location = recording.location,
                                durationMillis = recording.duration.inWholeMilliseconds,
                                idleIcon = Icons.Filled.Mic,
                                playLabel = stringResource(R.string.feature_recents_play_recording),
                                pauseLabel = stringResource(R.string.feature_recents_pause_recording),
                                unavailableLabel = stringResource(R.string.feature_recents_recording_unavailable),
                                idleTint = MaterialTheme.colorScheme.onSurface,
                                container = MaterialTheme.colorScheme.surfaceContainerHigh,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A round grey button under an expanded call, its icon in the action's colour. */
@Composable
private fun ExpandedAction(icon: ImageVector, label: String, onClick: () -> Unit, color: Color) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .pressable(onClick = onClick, pressedScale = 0.9f)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
    }
}

/** The call type's colour: missed red, outgoing green, the rest grey. */
@Composable
internal fun CallType.tint(): Color = when {
    isMissedKind -> MaterialTheme.colorScheme.error
    this == CallType.Outgoing -> ParloGreen
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** The scopes a row's pieces need to move between its compact and expanded layouts. */
private class RowMorph(val shared: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

/** The pieces a row shares between its compact and expanded layouts. */
private enum class MorphKey { Icon, Title, Detail, Time }

/**
 * Moves and resizes this piece between the row's two layouts. Text is scaled, not re-laid out,
 * so it grows smoothly instead of re-wrapping each frame; if the two versions differ (the count
 * after a name, a colour), they cross-fade while moving.
 */
@Composable
private fun Modifier.morph(morph: RowMorph, key: MorphKey): Modifier = with(morph.shared) {
    sharedBounds(
        sharedContentState = rememberSharedContentState(key),
        animatedVisibilityScope = morph.visibility,
        // Both versions sit in the same moving bounds, so a short cross-fade reads as one piece
        // changing weight or colour, never as a gap or a double image.
        enter = fadeIn(tween(durationMillis = MORPH_FADE_MILLIS)),
        exit = fadeOut(tween(durationMillis = MORPH_FADE_MILLIS)),
        boundsTransform = MorphBounds,
        resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Fit, Alignment.CenterStart),
    )
}

private val MorphBounds = BoundsTransform { _, _ -> ParloMotion.standard() }

private const val MORPH_FADE_MILLIS = 120
