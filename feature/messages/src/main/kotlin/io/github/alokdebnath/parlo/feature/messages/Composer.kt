package io.github.alokdebnath.parlo.feature.messages

import android.net.Uri
import android.telephony.SmsMessage
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import io.github.alokdebnath.parlo.core.messaging.MessagingSim
import io.github.alokdebnath.parlo.core.messaging.QuickReply

/** The bottom of a chat: attachments waiting to go, the SIM, the text field and Send. */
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
    onSend: () -> Unit,
    /** Long-press on Send: pick a time for the message to go. */
    onSchedule: () -> Unit,
    quickReplies: List<QuickReply> = emptyList(),
    onQuickReply: (String) -> Unit = {},
) {
    val haptics = rememberHaptics()
    val canSend by remember(attachments) {
        derivedStateOf { draft.text.isNotBlank() || attachments.isNotEmpty() }
    }
    // How many texts a long message takes, shown once it runs past one or nears the end of one.
    val segments by remember(attachments) {
        derivedStateOf {
            if (attachments.isNotEmpty() ||
                draft.text.isEmpty()
            ) {
                null
            } else {
                SmsMessage.calculateLength(draft.text, false)
            }
        }
    }
    val empty by remember(attachments) { derivedStateOf { draft.text.isEmpty() && attachments.isEmpty() } }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 6.dp)) {
        // Ready-made replies, while nothing is typed yet.
        AnimatedVisibility(
            visible = empty && quickReplies.isNotEmpty(),
            enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
        ) {
            LazyRow(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            ) {
                items(quickReplies, key = { it.id }) { reply ->
                    Box(
                        Modifier
                            .animateItem()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Page))
                            .pressable(onClick = { onQuickReply(reply.text) }, pressedScale = PressScale.Button)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            reply.text,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 220.dp),
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = attachments.isNotEmpty(),
            enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
        ) {
            LazyRow(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            ) {
                items(attachments, key = { it.toString() }) { uri ->
                    AttachmentChip(uri, onRemove = { onRemoveAttachment(uri) }, modifier = Modifier.animateItem())
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            MoreMenuButton(
                contentDescription = stringResource(R.string.feature_messages_attach),
                icon = ParloIcons.PlusCircle,
                entries = listOf(
                    MenuEntry(stringResource(R.string.feature_messages_attach_media), onClick = onAddMedia),
                    MenuEntry(stringResource(R.string.feature_messages_attach_file), onClick = onAddFile),
                ),
            )
            Box(Modifier.weight(1f).padding(vertical = 4.dp)) {
                ParloTextField(
                    state = draft,
                    hint = stringResource(R.string.feature_messages_compose_hint),
                    clearDescription = stringResource(R.string.feature_messages_clear),
                    singleLine = false,
                    maxLines = 6,
                    backdrop = Backdrop.Page,
                )
            }
            if (sims.size > 1) SimSwitch(sims, sim, onChooseSim)
            SendButton(
                enabled = canSend,
                onClick = {
                    haptics.confirm()
                    onSend()
                },
                onLongClick = onSchedule,
            )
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
                modifier = Modifier.fillMaxWidth().padding(end = 24.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
    }
}

@Composable
private fun SendButton(enabled: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(
        if (enabled) colors.primary else colors.raisedOn(Backdrop.Page),
        ParloMotion.standard(),
        label = "send fill",
    )
    val tint by animateColorAsState(
        if (enabled) colors.onPrimary else colors.onSurfaceVariant,
        ParloMotion.standard(),
        label = "send tint",
    )
    val label = stringResource(R.string.feature_messages_send)
    val scheduleLabel = stringResource(R.string.feature_messages_schedule_title)
    Box(
        Modifier
            .padding(start = 6.dp, bottom = 4.dp)
            .size(48.dp)
            .clip(CircleShape)
            .background(fill)
            .pressable(
                onClick = onClick,
                onLongClick = onLongClick,
                enabled = enabled,
                pressedScale = PressScale.Icon,
                haptic = false,
                onClickLabel = label,
                onLongClickLabel = scheduleLabel,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(ParloIcons.PaperPlaneRightFill, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** Which SIM the message goes from: a small pill that steps to the next SIM on each tap. */
@Composable
private fun SimSwitch(sims: List<MessagingSim>, current: Int?, onChoose: (Int) -> Unit) {
    val index = sims.indexOfFirst { it.subscriptionId == current }.coerceAtLeast(0)
    val shown = sims[index]
    val label = stringResource(R.string.feature_messages_sim_switch, shown.slot + 1, shown.label)
    val color = shown.color?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val next = sims[(index + 1) % sims.size].subscriptionId
    // A 48dp touch target around the small pill.
    Box(
        Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .pressable(onClick = { onChoose(next) }, pressedScale = PressScale.Button)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Page))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            AnimatedContent(
                targetState = shown.slot + 1,
                transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                label = "sim",
            ) { slot ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(ParloIcons.SimCard, null, tint = color, modifier = Modifier.size(16.dp))
                    Text(slot.toString(), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun AttachmentChip(uri: Uri, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    // Room above and beside the picture for the remove button's 48dp touch target.
    Box(modifier.size(84.dp)) {
        AsyncImage(
            model = uri,
            contentDescription = stringResource(R.string.feature_messages_attachment),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(72.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Page)),
        )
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
