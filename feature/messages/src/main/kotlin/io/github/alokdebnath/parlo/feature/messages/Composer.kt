package io.github.alokdebnath.parlo.feature.messages

import android.net.Uri
import android.telephony.SmsMessage
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import io.github.alokdebnath.parlo.core.messaging.MessagingSim
import io.github.alokdebnath.parlo.core.messaging.QuickReply
import io.github.alokdebnath.parlo.core.messaging.SimpleCharacters
import io.github.alokdebnath.parlo.core.messaging.VCards

/**
 * The bottom of a chat, in the spirit of iMessage: a round + for attachments, and a pill-shaped
 * field that holds the SIM and, once there is something to send, the round send arrow. Above it,
 * quick replies while nothing is typed, and the attachments waiting to go.
 *
 * The + menu offers Gallery ([onAddMedia]), Camera, Contact, Location and Files ([onAddFile]).
 * Camera photos, contact cards and voice messages are handed to [onAttach] as files to attach; a
 * recorded voice message goes to [onVoiceMessage] (the same as [onAttach] unless the caller sends
 * it at once). Location is written into [draft]. Contact and Location need no wiring.
 * With [simpleCharacters] on, the text counter counts the message as it will go, with plain letters.
 * While the field is empty the round button is a microphone: tap to record, then the bin
 * deletes and the round send button hands the recording over.
 *
 * [onSend] gets where the typed text sits on screen, so the message can fly from there to its
 * bubble ([MessageFlight]). A long press on the arrow schedules instead ([onSchedule]).
 */
@Composable
internal fun Composer(
    draft: TextFieldState,
    attachments: List<Uri>,
    sims: List<MessagingSim>,
    sim: Int?,
    onChooseSim: (Int) -> Unit,
    onAddMedia: () -> Unit,
    onAddFile: () -> Unit,
    onRemoveAttachment: (Uri) -> Unit,
    onSend: (from: Rect) -> Unit,
    onSchedule: () -> Unit,
    quickReplies: List<QuickReply> = emptyList(),
    onQuickReply: (String) -> Unit = {},
    onAttach: (List<Uri>) -> Unit = {},
    onVoiceMessage: (Uri) -> Unit = { onAttach(listOf(it)) },
    simpleCharacters: Boolean = false,
) {
    val haptics = rememberHaptics()
    val attachActions = rememberAttachActions(draft, onAttach)
    val voice = rememberVoiceState(onVoiceMessage)
    val startRecording = rememberStartRecording(voice)
    val canSend by remember(attachments) { derivedStateOf { draft.text.isNotBlank() || attachments.isNotEmpty() } }
    val empty by remember(attachments) { derivedStateOf { draft.text.isEmpty() && attachments.isEmpty() } }
    // How many texts a long message takes, shown once it runs past one or nears the end of one.
    val segments by remember(attachments, simpleCharacters) {
        derivedStateOf {
            if (attachments.isNotEmpty() ||
                draft.text.isEmpty()
            ) {
                null
            } else {
                SmsMessage.calculateLength(
                    draft.text.toString().let { if (simpleCharacters) SimpleCharacters.simplify(it) else it },
                    false,
                )
            }
        }
    }
    val fieldColor = MaterialTheme.colorScheme.raisedOn(Backdrop.Page)
    // Read only when Send is tapped: kept out of state, so the keyboard's movement redraws nothing.
    val textCoordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp)) {
        AnimatedVisibility(
            visible = empty && quickReplies.isNotEmpty(),
            enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
        ) {
            QuickReplyRow(quickReplies, onQuickReply)
        }
        AnimatedVisibility(
            visible = attachments.isNotEmpty(),
            enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
        ) {
            LazyRow(
                Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 56.dp),
            ) {
                items(attachments, key = { it.toString() }) { uri ->
                    AttachmentChip(uri, onRemove = { onRemoveAttachment(uri) }, modifier = Modifier.animateItem())
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.Bottom) {
            MoreMenuButton(
                contentDescription = stringResource(R.string.feature_messages_attach),
                icon = ParloIcons.Plus,
                entries = listOf(
                    MenuEntry(stringResource(R.string.feature_messages_attach_media), onClick = onAddMedia),
                    MenuEntry(stringResource(R.string.feature_messages_attach_camera), onClick = attachActions.camera),
                    MenuEntry(
                        stringResource(R.string.feature_messages_attach_contact),
                        onClick = attachActions.contact,
                    ),
                    MenuEntry(
                        stringResource(R.string.feature_messages_attach_location),
                        onClick = attachActions.location,
                    ),
                    MenuEntry(stringResource(R.string.feature_messages_attach_file), onClick = onAddFile),
                ),
            )
            Row(
                Modifier
                    .weight(1f)
                    .padding(bottom = 2.dp, end = 4.dp)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(fieldColor)
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                AnimatedContent(
                    targetState = voice.recording,
                    modifier = Modifier.weight(1f),
                    transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                    label = "field or recording",
                ) { recording ->
                    if (recording) {
                        RecordingBar(voice, Modifier.fillMaxWidth())
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            MessageField(
                                draft,
                                Modifier
                                    .weight(1f)
                                    .padding(vertical = 12.dp)
                                    .onGloballyPositioned { textCoordinates[0] = it },
                            )
                            if (sims.size > 1) SimSwitch(sims, sim, onChooseSim)
                        }
                    }
                }
                // The microphone while there is nothing to send; the arrow once there is.
                AnimatedContent(
                    targetState = canSend || voice.recording,
                    transitionSpec = {
                        (
                            scaleIn(
                                ParloMotion.bouncy(),
                                initialScale = 0.4f,
                            ) + fadeIn(ParloMotion.standard())
                            ) togetherWith
                            (scaleOut(ParloMotion.standard(), targetScale = 0.4f) + fadeOut(ParloMotion.standard()))
                    },
                    contentAlignment = Alignment.Center,
                    label = "send or microphone",
                ) { sending ->
                    if (sending) {
                        SendButton(
                            onClick = {
                                haptics.confirm()
                                if (voice.recording) {
                                    voice.finish()
                                } else {
                                    val text =
                                        textCoordinates[0]?.takeIf { it.isAttached }?.boundsInWindow() ?: Rect.Zero
                                    onSend(text)
                                }
                            },
                            onLongClick = if (voice.recording) null else onSchedule,
                        )
                    } else {
                        MicrophoneButton(onClick = startRecording)
                    }
                }
            }
        }
        val counter = segments?.takeIf { it[0] > 1 || it[2] <= COUNTER_FROM_REMAINING }
        AnimatedVisibility(
            visible = counter != null,
            enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
        ) {
            val shown = counter ?: intArrayOf(1, 0, 0, 0)
            Text(
                stringResource(R.string.feature_messages_counter, shown[2], shown[0]),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, end = 24.dp),
                textAlign = TextAlign.End,
            )
        }
    }
}

/** The text field itself, borderless inside the pill, with its hint while empty. */
@Composable
private fun MessageField(draft: TextFieldState, modifier: Modifier = Modifier) {
    val hint = stringResource(R.string.feature_messages_compose_hint)
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        state = draft,
        modifier = modifier,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = MAX_LINES),
        decorator = { field ->
            Box {
                if (draft.text.isEmpty()) {
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                field()
            }
        },
    )
}

/** The round accent arrow inside the field; a long press schedules the message instead. */
@Composable
private fun SendButton(onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    val label = stringResource(R.string.feature_messages_send)
    val scheduleLabel = stringResource(R.string.feature_messages_schedule_title)
    // 48dp to touch, 36dp to see.
    Box(
        Modifier
            .size(48.dp)
            .pressable(
                onClick = onClick,
                onLongClick = onLongClick,
                pressedScale = PressScale.Icon,
                haptic = false,
                onClickLabel = label,
                onLongClickLabel = scheduleLabel,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(ParloIcons.ArrowUp, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
        }
    }
}

/** The microphone in the field's corner, while there is nothing to send: tap to start a voice message. */
@Composable
private fun MicrophoneButton(onClick: () -> Unit) {
    val label = stringResource(R.string.feature_messages_voice_record)
    Box(
        Modifier
            .size(48.dp)
            .pressable(onClick = onClick, pressedScale = PressScale.Icon)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            ParloIcons.Microphone,
            null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Ready-made replies, while nothing is typed: one tap puts the words in the field. */
@Composable
private fun QuickReplyRow(replies: List<QuickReply>, onPick: (String) -> Unit) {
    LazyRow(
        Modifier.fillMaxWidth().padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        items(replies, key = { it.id }) { reply ->
            Box(
                Modifier
                    .animateItem()
                    .heightIn(min = 48.dp)
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Page))
                    .pressable(onClick = { onPick(reply.text) }, pressedScale = PressScale.Button)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    reply.text,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 220.dp),
                )
            }
        }
    }
}

/** Which SIM the message goes from: a small chip in the field that steps to the next SIM on each tap. */
@Composable
private fun SimSwitch(sims: List<MessagingSim>, current: Int?, onChoose: (Int) -> Unit) {
    val index = sims.indexOfFirst { it.subscriptionId == current }.coerceAtLeast(0)
    val shown = sims[index]
    val label = stringResource(R.string.feature_messages_sim_switch, shown.slot + 1, shown.label)
    val color = shown.color?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val next = sims[(index + 1) % sims.size].subscriptionId
    Box(
        Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .pressable(onClick = { onChoose(next) }, pressedScale = PressScale.Button)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = shown.slot + 1,
            transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
            label = "sim",
        ) { slot ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Icon(ParloIcons.SimCard, null, tint = color, modifier = Modifier.size(16.dp))
                Text(
                    slot.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AttachmentChip(uri: Uri, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val type = remember(uri) { runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty() }
    // Room above and beside the picture for the remove button's 48dp touch target.
    Box(modifier.size(84.dp)) {
        val tile = Modifier
            .align(Alignment.BottomStart)
            .size(72.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Page))
        if (type.startsWith("image/") || type.startsWith("video/")) {
            AsyncImage(
                model = uri,
                contentDescription = stringResource(R.string.feature_messages_attachment),
                contentScale = ContentScale.Crop,
                modifier = tile,
            )
        } else {
            // Voice messages, contact cards and other files have no picture: a glyph and what they are.
            val (icon, label) = when {
                type.startsWith("audio/") -> ParloIcons.Microphone to R.string.feature_messages_attachment_audio
                type == VCards.MIME_TYPE -> ParloIcons.User to R.string.feature_messages_attachment_contact
                else -> ParloIcons.Paperclip to R.string.feature_messages_attachment_file
            }
            val text = stringResource(label)
            Column(
                tile.semantics { contentDescription = text }.padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                Text(
                    text,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val removeLabel = stringResource(R.string.feature_messages_remove_attachment)
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(48.dp)
                .pressable(onClick = onRemove, pressedScale = PressScale.Icon)
                .semantics { contentDescription = removeLabel },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.inverseSurface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    ParloIcons.X,
                    null,
                    tint = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/** The counter shows once a single text has this few characters left. */
private const val COUNTER_FROM_REMAINING = 20
private const val MAX_LINES = 6
