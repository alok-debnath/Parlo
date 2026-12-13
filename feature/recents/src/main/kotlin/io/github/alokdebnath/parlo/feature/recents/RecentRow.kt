package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.component.AudioClipPlayer
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.SelectableLeading
import io.github.alokdebnath.parlo.core.designsystem.component.SwipeAction
import io.github.alokdebnath.parlo.core.designsystem.component.SwipeActionsRow
import io.github.alokdebnath.parlo.core.designsystem.component.callKind
import io.github.alokdebnath.parlo.core.designsystem.component.displayName
import io.github.alokdebnath.parlo.core.designsystem.component.highlightRanges
import io.github.alokdebnath.parlo.core.designsystem.component.icon
import io.github.alokdebnath.parlo.core.designsystem.component.label
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDuration
import io.github.alokdebnath.parlo.core.designsystem.format.rememberTimeOfDay
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.SharedKeys
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.sharedTextAcrossScreens
import io.github.alokdebnath.parlo.core.designsystem.theme.ActionBlue
import io.github.alokdebnath.parlo.core.designsystem.theme.ActionWhatsApp
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallLogGroup
import io.github.alokdebnath.parlo.core.model.CallType
import io.github.alokdebnath.parlo.core.model.Recording
import io.github.alokdebnath.parlo.core.model.SavedTypedDigits
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import io.github.alokdebnath.parlo.core.model.isMissedKind
import io.github.alokdebnath.parlo.core.telecom.WhatsApp
import io.github.alokdebnath.parlo.core.telecom.rememberWhatsAppFor

/**
 * One line of Recents: tap to expand with Call, Message and Details; swipe right to call and
 * left to message; long-press to start selecting.
 */
private val RECENT_ROW_START = 18.dp
private val RECENT_LEADING_SIZE = 22.dp
private val RECENT_ROW_GAP = 16.dp

/** Between a row's SIM label and its number. */
private const val DETAIL_GAP = "  "

/** Where a row's text starts: the divider under a row begins here. */
internal val RECENT_TEXT_START = RECENT_ROW_START + RECENT_LEADING_SIZE + RECENT_ROW_GAP

@Composable
internal fun RecentRow(
    group: CallLogGroup,
    name: String?,
    /** The contact's current photo; the call log's cached one is the fallback. */
    photoUri: String?,
    recordings: List<Recording>,
    voiceMessages: List<VoiceMessage>,
    typedDigits: SavedTypedDigits?,
    onCallTyped: (String) -> Unit,
    onDeleteTyped: (SavedTypedDigits) -> Unit,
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
    /** While searching: how the call matched, to highlight the letters or digits that did. */
    match: CallMatch? = null,
) {
    val call = group.latest
    val hasNumber = call.number.isNotEmpty()
    val shownName = call.shownName(name)
    // A blank cached name is no name: the number or the reason there is none shows instead.
    val title = shownName ?: call.copy(cachedName = null).displayName()
    val named = shownName != null
    val highlight = MaterialTheme.colorScheme.primary
    // The title is the name, or the number when there is no name: highlight whichever it is. An
    // unnamed title is call.number as stored, which is what numberRanges index.
    val titleText = remember(title, match, named, highlight) {
        highlightRanges(title, (if (named) match?.nameRanges else match?.numberRanges).orEmpty(), highlight)
    }
    // A number that matched is shown under the name, so the match can be seen.
    val showNumber = named && match?.numberRanges?.isNotEmpty() == true
    val account = call.account?.label
    val detailText = remember(account, call.cachedNumberLabel, call.number, call.location, named, match, highlight) {
        val second = when {
            showNumber -> call.number
            named -> call.cachedNumberLabel ?: call.number
            else -> call.location
        }
        val line =
            detailLine(listOf(account, second), DETAIL_GAP, if (showNumber) 1 else null, match?.numberRanges.orEmpty())
        highlightRanges(line.text, line.ranges, highlight)
    }

    SwipeActionsRow(
        startAction = SwipeAction(
            ParloIcons.PhoneFill,
            stringResource(R.string.feature_recents_call),
            ParloGreen,
            onTrigger = onCall,
        )
            .takeIf { hasNumber },
        endAction = SwipeAction(
            ParloIcons.ChatCircleDotsFill,
            stringResource(R.string.feature_recents_message),
            MaterialTheme.colorScheme.primary,
            onTrigger = onMessage,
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
                    pressedScale = PressScale.Row,
                    highlight = true,
                ),
        ) {
            // The row's own pieces (direction icon, name, number, time) move and resize into the
            // expanded layout instead of being swapped for it; only new pieces fade in. That
            // machinery is only there while the row is open or moving: a closed row is the plain
            // compact line, which keeps scrolling through a long list light.
            val open = expanded && !selecting
            val header = remember { MutableTransitionState(open) }
            header.targetState = open
            if (open || header.currentState || !header.isIdle) {
                SharedTransitionLayout {
                    rememberTransition(header, label = "row header").AnimatedContent(
                        transitionSpec = {
                            fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) using
                                SizeTransform(clip = false) { _, _ -> ParloMotion.standard() }
                        },
                    ) { shown ->
                        val morph = RowMorph(this@SharedTransitionLayout, this)
                        if (shown) {
                            ExpandedHeader(
                                call = call,
                                title = titleText,
                                shownName = shownName,
                                photoUri = photoUri,
                                match = match,
                                recordings = recordings,
                                typedDigits = typedDigits,
                                onCallTyped = onCallTyped,
                                onDeleteTyped = onDeleteTyped,
                                morph = morph,
                            )
                        } else {
                            CompactHeader(
                                group,
                                titleText,
                                detailText,
                                selecting,
                                selected,
                                recordings,
                                voiceMessages,
                                morph,
                            )
                        }
                    }
                }
            } else {
                CompactHeader(
                    group,
                    titleText,
                    detailText,
                    selecting,
                    selected,
                    recordings,
                    voiceMessages,
                    morph = null,
                )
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
                            // Several messages on one row each say when they came, so they can be told apart.
                            if (voiceMessages.size > 1) VoiceMessageLabel(message)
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
                    val whatsApp = rememberWhatsAppFor(call.number)
                    val context = LocalContext.current
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        if (hasNumber) {
                            ExpandedAction(
                                ParloIcons.PhoneFill,
                                stringResource(R.string.feature_recents_call),
                                onCall,
                                ParloGreen,
                            )
                            ExpandedAction(
                                ParloIcons.ChatCircleDotsFill,
                                stringResource(R.string.feature_recents_message),
                                onMessage,
                                ActionBlue,
                            )
                            AnimatedVisibility(
                                visible = whatsApp.isNotEmpty(),
                                enter = fadeIn(ParloMotion.standard()) + expandHorizontally(ParloMotion.standard()),
                                exit = fadeOut(ParloMotion.standard()) + shrinkHorizontally(ParloMotion.standard()),
                            ) {
                                ExpandedAction(
                                    ParloIcons.WhatsappLogoFill,
                                    stringResource(R.string.feature_recents_whatsapp),
                                    {
                                        WhatsApp.open(
                                            context,
                                            call.number,
                                            whatsApp.firstOrNull() ?: return@ExpandedAction,
                                        )
                                    },
                                    ActionWhatsApp,
                                )
                            }
                        }
                        ExpandedAction(
                            ParloIcons.ListBullets,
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
    /** The title with the search match highlighted, so it stays highlighted as the row expands. */
    title: AnnotatedString,
    shownName: String?,
    photoUri: String?,
    match: CallMatch?,
    recordings: List<Recording>,
    typedDigits: SavedTypedDigits?,
    onCallTyped: (String) -> Unit,
    onDeleteTyped: (SavedTypedDigits) -> Unit,
    morph: RowMorph,
) {
    val typeColor = call.type.tint()
    val highlight = MaterialTheme.colorScheme.primary
    val numberLine = remember(call.cachedNumberLabel, call.number, call.location, shownName, match, highlight) {
        if (shownName == null) {
            AnnotatedString(call.location.orEmpty())
        } else {
            val line = detailLine(
                listOf(call.cachedNumberLabel, call.number.ifEmpty { null }),
                " ",
                1,
                match?.numberRanges.orEmpty(),
            )
            highlightRanges(line.text, line.ranges, highlight)
        }
    }
    // The recording being played, if any: its player takes the whole width below the name.
    // Kept by id, so a recording removed meanwhile falls back to the pills. Collapsing the row
    // disposes the player, which stops the audio.
    var playingId by remember(call.id) { mutableStateOf<Long?>(null) }
    val playing = recordings.firstOrNull { it.id == playingId }
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 20.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.morph(morph, MorphKey.Title),
                )
                if (numberLine.isNotEmpty()) {
                    Text(
                        numberLine,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp).morph(morph, MorphKey.Detail),
                    )
                }
            }
            Avatar(
                name = shownName,
                photoUri = photoUri ?: call.cachedPhotoUri,
                size = 60.dp,
                // Flies into the call details' large picture when Details opens.
                modifier = Modifier.sharedTextAcrossScreens(SharedKeys.avatar(call.number)),
            )
        }
        // The call's details with its recordings' Play pills, or, while one plays, a full-width
        // player to scrub through it. It folds back into the pill when the recording ends.
        AnimatedContent(
            targetState = playing,
            transitionSpec = {
                // The player grows out of the pill at the end, and shrinks back into it.
                (
                    fadeIn(
                        ParloMotion.standard(),
                    ) + expandHorizontally(ParloMotion.standard(), expandFrom = Alignment.End)
                    )
                    .togetherWith(
                        fadeOut(ParloMotion.standard()) +
                            shrinkHorizontally(ParloMotion.standard(), shrinkTowards = Alignment.End),
                    )
                    .using(SizeTransform(clip = false))
            },
            contentAlignment = Alignment.CenterEnd,
            label = "recording player",
        ) { recording ->
            if (recording != null) {
                AudioClipPlayer(
                    location = recording.location,
                    durationMillis = recording.duration.inWholeMilliseconds,
                    playLabel = stringResource(R.string.feature_recents_play_recording),
                    pauseLabel = stringResource(R.string.feature_recents_pause_recording),
                    unavailableLabel = stringResource(R.string.feature_recents_recording_unavailable),
                    positionLabel = stringResource(R.string.feature_recents_recording_position),
                    autoPlay = true,
                    onFinished = { playingId = null },
                    onClose = { playingId = null },
                    closeLabel = stringResource(R.string.feature_recents_close_player),
                    modifier = Modifier.padding(top = 12.dp),
                )
            } else {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                call.type.icon,
                                contentDescription = null,
                                tint = typeColor,
                                modifier = Modifier.morph(morph, MorphKey.Icon).size(16.dp),
                            )
                            val kind = call.type.callKind()
                            val duration = rememberDuration(call.durationSeconds)
                            Text(
                                if (call.durationSeconds > 0) "$kind, $duration" else kind,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                color = typeColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                        Text(
                            rememberTimeOfDay(call.dateMillis),
                            style = ParloThemeExtras.typography.listCaption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.morph(morph, MorphKey.Time),
                        )
                    }
                    if (recordings.isNotEmpty()) {
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            recordings.forEachIndexed { index, recording ->
                                key(recording.id) {
                                    PlayPill(
                                        text = if (recordings.size == 1) {
                                            stringResource(R.string.feature_recents_play)
                                        } else {
                                            stringResource(R.string.feature_recents_play_numbered, index + 1)
                                        },
                                        description = if (recordings.size == 1) {
                                            stringResource(R.string.feature_recents_play_recording)
                                        } else {
                                            stringResource(
                                                R.string.feature_recents_play_recording_of,
                                                index + 1,
                                                recordings.size,
                                            )
                                        },
                                        onClick = { playingId = recording.id },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        TypedDigitsLine(typedDigits, onCall = onCallTyped, onDelete = onDeleteTyped)
    }
}

/** "Play": a slim pill that opens a recording's player in place; the touch area stays 48dp tall. */
@Composable
private fun PlayPill(text: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .pressable(onClick = onClick, role = Role.Button, pressedScale = PressScale.Button)
            .semantics(mergeDescendants = true) { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Card))
                .padding(start = 10.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                ParloIcons.PlayFill,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                modifier = Modifier.clearAndSetSemantics {},
            )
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
            .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Card))
            .pressable(onClick = onClick, pressedScale = PressScale.Tile)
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

/** A closed row's line: the call's direction, the name and number, and the time. */
@Composable
private fun CompactHeader(
    group: CallLogGroup,
    titleText: AnnotatedString,
    detailText: AnnotatedString,
    selecting: Boolean,
    selected: Boolean,
    recordings: List<Recording>,
    voiceMessages: List<VoiceMessage>,
    /** Null when the row isn't open or moving, so there is nothing to morph with. */
    morph: RowMorph?,
) {
    val call = group.latest
    val missed = call.type.isMissedKind
    Row(
        modifier = Modifier.padding(
            start = RECENT_ROW_START,
            end = 20.dp,
            top = 16.dp,
            bottom = 16.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RECENT_ROW_GAP),
    ) {
        // One UI leads with the call's direction, not a picture: quicker to scan.
        // Entering selection, the call's icon turns into its checkbox and back.
        SelectableLeading(selecting = selecting, selected = selected, size = RECENT_LEADING_SIZE) {
            Icon(
                call.type.icon,
                contentDescription = call.type.label(),
                modifier = Modifier.morph(morph, MorphKey.Icon).size(18.dp),
                tint = call.type.tint(),
            )
        }
        Column(Modifier.weight(1f)) {
            // The name alone is the shared piece, so it grows into the expanded title
            // as the same text; the count beside it just fades. TalkBack reads both
            // as one.
            Row(Modifier.semantics(mergeDescendants = true) {}) {
                Text(
                    text = titleText,
                    style = ParloThemeExtras.typography.listTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).morph(morph, MorphKey.Title),
                )
                if (group.count > 1) {
                    Text(
                        text = " (${group.count})",
                        style = ParloThemeExtras.typography.listTitle,
                        maxLines = 1,
                    )
                }
            }
            if (detailText.isNotEmpty()) {
                Text(
                    text = detailText,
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
                text = rememberTimeOfDay(call.dateMillis),
                style = ParloThemeExtras.typography.listCaption,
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
                        VoiceMessageMark(unheard = voiceMessages.any { it.isNew })
                    }
                    if (recordings.isNotEmpty()) {
                        Icon(
                            ParloIcons.Microphone,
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
private fun Modifier.morph(morph: RowMorph?, key: MorphKey): Modifier = if (morph ==
    null
) {
    this
} else {
    with(morph.shared) {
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
}

private val MorphBounds = BoundsTransform { _, _ -> ParloMotion.standard() }

private const val MORPH_FADE_MILLIS = 120

/**
 * The voicemail mark under a call's time: a grey icon, with a small accent dot while a message
 * is unheard. The dot fades and shrinks away once it has been played.
 */
@Composable
private fun VoiceMessageMark(unheard: Boolean) {
    Box {
        Icon(
            ParloIcons.Voicemail,
            contentDescription = stringResource(
                if (unheard) R.string.feature_recents_new_voice_message else R.string.feature_recents_voice_message,
            ),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        AnimatedVisibility(
            visible = unheard,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp),
            enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy()),
            exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard()),
        ) {
            // A thin ring in the card's colour keeps the dot clear against any accent.
            Box(
                Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/**
 * Above one of several voice messages on a row: the voicemail mark and when it came, clear but
 * small, with the same unheard dot as the row. The length is already in the player.
 */
@Composable
private fun VoiceMessageLabel(message: VoiceMessage) {
    Row(
        // One TalkBack stop: "New voice message, 6:22 AM".
        modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 2.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        VoiceMessageMark(unheard = message.isNew)
        Text(
            rememberTimeOfDay(message.receivedAt.toEpochMilliseconds()),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
