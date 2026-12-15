package io.github.alokdebnath.parlo.feature.messages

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable

/**
 * The chat's top bar, as iMessage lays it out: back on the left, the person's picture and name in
 * the middle (a tap opens their contact), and Call and the menu on the right.
 */
@Composable
internal fun ChatTopBar(
    state: ConversationUiState,
    onBack: () -> Unit,
    onCall: () -> Unit,
    onOpenContact: () -> Unit,
    onAddContact: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleBlock: () -> Unit,
    onChatTheme: () -> Unit,
    onDeleteAll: () -> Unit,
) {
    val person = state.people.singleOrNull()
    Box(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Box(Modifier.align(Alignment.CenterStart)) { ParloBackButton(onBack) }
        Column(
            Modifier
                .align(Alignment.Center)
                .widthIn(max = 220.dp)
                .clip(RoundedCornerShape(16.dp))
                .pressable(
                    onClick = if (person?.contactId !=
                        null
                    ) {
                        onOpenContact
                    } else {
                        null
                    },
                    pressedScale = PressScale.Button,
                )
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.isGroup) {
                GroupAvatar(size = 44.dp)
            } else {
                Avatar(name = person?.name ?: state.title, photoUri = person?.photoUri, size = 44.dp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    state.title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp).weight(1f, fill = false).semantics { heading() },
                )
                if (state.muted) {
                    Icon(
                        ParloIcons.BellOff,
                        contentDescription = stringResource(R.string.feature_messages_muted),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp).size(12.dp),
                    )
                }
            }
            if (state.isGroup) {
                Text(
                    pluralStringResource(R.plurals.feature_messages_people, state.people.size, state.people.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(
                visible = state.callableNumber != null,
                enter = fadeIn(ParloMotion.standard()),
                exit = fadeOut(ParloMotion.standard()),
            ) {
                ParloIconButton(ParloIcons.Phone, stringResource(R.string.feature_messages_call), onClick = onCall)
            }
            MoreMenuButton(
                contentDescription = stringResource(R.string.feature_messages_more),
                entries = listOfNotNull(
                    person?.contactId?.let {
                        MenuEntry(stringResource(R.string.feature_messages_view_contact), onClick = onOpenContact)
                    },
                    person?.takeIf { it.contactId == null && isDialable(it.number) }?.let {
                        MenuEntry(stringResource(R.string.feature_messages_add_contact), onClick = onAddContact)
                    },
                    MenuEntry(stringResource(R.string.feature_messages_chat_theme), onClick = onChatTheme),
                    MenuEntry(
                        stringResource(
                            if (state.muted) R.string.feature_messages_unmute else R.string.feature_messages_mute,
                        ),
                        onClick = onToggleMute,
                    ),
                    MenuEntry(
                        stringResource(
                            if (state.blocked) R.string.feature_messages_unblock else R.string.feature_messages_block,
                        ),
                        destructive = !state.blocked,
                        onClick = onToggleBlock,
                    ).takeIf { state.people.isNotEmpty() && state.people.all { isDialable(it.number) } },
                    MenuEntry(
                        stringResource(R.string.feature_messages_delete_conversation),
                        destructive = true,
                        onClick = onDeleteAll,
                    ),
                ),
            )
        }
    }
}

/** A banner under the top bar when a chat's messages read like a scam, with Block and "It's fine". */
@Composable
internal fun ScamWarning(visible: Boolean, canBlock: Boolean, onBlock: () -> Unit, onDismiss: () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
        exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    ParloIcons.ShieldWarning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    stringResource(R.string.feature_messages_scam_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Text(
                stringResource(R.string.feature_messages_scam_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Android's block list takes phone numbers only; a sender id is blocked with a rule.
                if (canBlock) ParloButton(text = stringResource(R.string.feature_messages_block), onClick = onBlock)
                ParloButton(
                    text = stringResource(R.string.feature_messages_not_scam),
                    onClick = onDismiss,
                    style = ButtonStyle.Text,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

/** Where the composer would be, when there is no sending: a line saying why, and the fix if there is one. */
@Composable
internal fun ComposerNotice(text: String, action: String?, onAction: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (action != null) ParloButton(text = action, onClick = onAction, modifier = Modifier.fillMaxWidth())
    }
}
