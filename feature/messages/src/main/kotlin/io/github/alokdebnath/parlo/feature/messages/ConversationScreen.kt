package io.github.alokdebnath.parlo.feature.messages

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.BottomAction
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.HideTabBar
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ReportContentReady
import io.github.alokdebnath.parlo.core.designsystem.component.SelectionBars
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.messaging.MessageNotSent
import io.github.alokdebnath.parlo.core.messaging.ScheduledMessage
import io.github.alokdebnath.parlo.core.messaging.SmsRole
import io.github.alokdebnath.parlo.core.model.Message
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** One conversation, by the thread the message store keeps it in. */
@Serializable
data class ConversationKey(
    val threadId: Long,
    val draft: String? = null,
    /** Content URIs of files shared into Parlo, to send in this conversation. */
    val attachments: List<String> = emptyList(),
) : NavKey

@Composable
fun ConversationScreen(
    key: ConversationKey,
    onBack: () -> Unit,
    onOpenContact: (contactId: Long) -> Unit,
    onAddContact: (number: String) -> Unit,
    viewModel: ConversationViewModel = hiltViewModel<ConversationViewModel, ConversationViewModel.Factory>(
        key = "conversation-${key.threadId}",
    ) { it.create(key.threadId) },
) {
    HideTabBar()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReportContentReady(!state.loading)
    val context = LocalContext.current
    val resources = LocalResources.current
    val messenger = rememberMessenger()
    val undoLabel = stringResource(R.string.feature_messages_undo)
    val draft = rememberTextFieldState(key.draft.orEmpty())
    var scheduling by rememberSaveable { mutableStateOf(false) }
    var scamDismissed by rememberSaveable { mutableStateOf(false) }
    var scheduledOptions by rememberSaveable { mutableStateOf<Long?>(null) }
    var details by remember { mutableStateOf<Message?>(null) }
    // Files shared into Parlo wait in the composer, once.
    var sharedTaken by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(key.attachments) {
        if (!sharedTaken && key.attachments.isNotEmpty()) {
            viewModel.addAttachments(key.attachments.map(android.net.Uri::parse))
            sharedTaken = true
        }
    }
    // Whatever was left typed comes back, and is kept again when the screen goes.
    LaunchedEffect(viewModel) {
        if (key.draft == null && draft.text.isEmpty()) {
            viewModel.draft()?.let { saved -> draft.edit { replace(0, length, saved) } }
        }
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.onShown()
        onPauseOrDispose {
            viewModel.onHidden()
            viewModel.saveDraft(draft.text.toString())
        }
    }
    val roleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.onShown()
    }
    val pickMedia =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_ATTACHMENTS)) {
            viewModel.addAttachments(it)
        }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        viewModel.addAttachments(it)
    }
    val listState = rememberLazyListState()
    val undoScope = rememberCoroutineScope()
    // A message held after Send can be taken back for its few seconds.
    LaunchedEffect(viewModel) {
        viewModel.heldMessages.collect { held ->
            messenger.show(
                resources.getQuantityString(R.plurals.feature_messages_sending_in, held.seconds, held.seconds),
                undoLabel,
            ) {
                undoScope.launch { if (viewModel.undoSend(held)) draft.putBack(held.text) }
            }
        }
    }
    // A message that didn't go comes back to the composer, with a word on why.
    LaunchedEffect(viewModel) {
        viewModel.sendFailures.collect { failure ->
            draft.putBack(failure.text)
            viewModel.restore(failure)
            messenger.show(resources.getString(failure.reason.message()))
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding()) {
            ConversationTopBar(
                state = state,
                onBack = onBack,
                onCall = viewModel::call,
                onOpenContact = { state.people.singleOrNull()?.contactId?.let(onOpenContact) },
                onAddContact = { state.people.singleOrNull()?.number?.let(onAddContact) },
                onToggleMute = { viewModel.setMuted(!state.muted) },
                onToggleBlock = { viewModel.setBlocked(!state.blocked) },
                onDeleteAll = {
                    viewModel.deleteConversation()
                    messenger.show(
                        resources.getQuantityString(R.plurals.feature_messages_trashed, 1, 1),
                        undoLabel,
                        viewModel::restoreConversation,
                    )
                    onBack()
                },
            )
            ScamWarning(
                visible = state.looksLikeScam && !scamDismissed,
                canBlock = state.callableNumber != null,
                onBlock = {
                    viewModel.setBlocked(true)
                    scamDismissed = true
                },
                onDismiss = {
                    scamDismissed = true
                    viewModel.markNotSpam()
                },
            )
            MessageList(
                messages = state.messages,
                people = state.people,
                isGroup = state.isGroup,
                selected = state.selected,
                selecting = state.selecting,
                listState = listState,
                onToggle = viewModel::toggleSelected,
                onRetry = viewModel::resend,
                onDownload = viewModel::download,
                scheduled = state.scheduled,
                onScheduledClick = { id ->
                    // A message held after Send is taken back with one tap; a scheduled one offers options.
                    val message = state.scheduled.firstOrNull { it.id == id }
                    if (message?.held == true) {
                        undoScope.launch { viewModel.takeBack(id)?.let { draft.putBack(it) } }
                    } else {
                        scheduledOptions = id
                    }
                },
                starred = state.starred,
                onRemind = { _, due ->
                    undoScope.launch {
                        val at = viewModel.remind(due)
                        messenger.show(
                            if (at != null) {
                                resources.getString(R.string.feature_messages_reminder_set, dateTimeText(context, at))
                            } else {
                                resources.getString(R.string.feature_messages_reminder_too_late)
                            },
                        )
                    }
                },
                hasOlder = state.hasOlder,
                onLoadOlder = viewModel::loadOlder,
                modifier = Modifier.weight(1f),
            )
            AnimatedContent(
                targetState = when {
                    !state.isDefault -> ComposerMode.NotDefault
                    !state.canReply && !state.loading -> ComposerMode.NoReply
                    else -> ComposerMode.Compose
                },
                transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                label = "composer",
            ) { mode ->
                when (mode) {
                    ComposerMode.Compose -> Composer(
                        draft = draft,
                        attachments = state.attachments,
                        sims = state.sims,
                        sim = state.sim,
                        onChooseSim = viewModel::chooseSim,
                        onAddMedia = {
                            pickMedia.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                            )
                        },
                        onAddFile = { pickFile.launch(arrayOf("*/*")) },
                        onRemoveAttachment = viewModel::removeAttachment,
                        onSend = {
                            if (viewModel.send(draft.text.toString())) draft.edit { replace(0, length, "") }
                        },
                        onSchedule = { scheduling = true },
                        quickReplies = state.quickReplies,
                        onQuickReply = { reply -> draft.edit { replace(0, length, reply) } },
                    )

                    ComposerMode.NotDefault -> ComposerNotice(
                        text = stringResource(R.string.feature_messages_not_default_message),
                        action = stringResource(R.string.feature_messages_setup_action),
                        onAction = { SmsRole.requestIntent(context)?.let(roleRequest::launch) },
                    )

                    ComposerMode.NoReply -> ComposerNotice(
                        text = stringResource(R.string.feature_messages_no_reply),
                        action = null,
                        onAction = {},
                    )
                }
            }
        }

        val count = state.selected.size
        SelectionBars(
            visible = state.selecting,
            title = pluralStringResource(R.plurals.feature_messages_selected_messages, count, count),
            allSelected = count > 0 && count == state.messages.size,
            onToggleAll = { if (count == state.messages.size) viewModel.clearSelection() else viewModel.selectAll() },
            onCancel = viewModel::clearSelection,
            actions = listOfNotNull(
                BottomAction(
                    ParloIcons.ListBullets,
                    stringResource(R.string.feature_messages_details),
                    onClick = {
                        details = viewModel.selectedMessage()
                        viewModel.clearSelection()
                    },
                ).takeIf { count == 1 },
                BottomAction(
                    if (state.messages.any { it.key in state.selected && it.key !in state.starred }) {
                        ParloIcons.Star
                    } else {
                        ParloIcons.StarFill
                    },
                    stringResource(
                        if (state.messages.any { it.key in state.selected && it.key !in state.starred }) {
                            R.string.feature_messages_star
                        } else {
                            R.string.feature_messages_unstar
                        },
                    ),
                    onClick = viewModel::toggleStarSelected,
                    enabled = count > 0,
                ),
                BottomAction(
                    ParloIcons.Copy,
                    stringResource(R.string.feature_messages_copy),
                    onClick = {
                        ExternalActions.copy(context, "message", viewModel.selectedText())
                        viewModel.clearSelection()
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            messenger.show(resources.getString(R.string.feature_messages_copied))
                        }
                    },
                    enabled = state.messages.any { it.key in state.selected && it.body.isNotEmpty() },
                ),
                BottomAction(
                    ParloIcons.ShareNetwork,
                    stringResource(R.string.feature_messages_share),
                    onClick = {
                        ExternalActions.share(context, viewModel.selectedText())
                        viewModel.clearSelection()
                    },
                    enabled = state.messages.any { it.key in state.selected && it.body.isNotEmpty() },
                ),
                BottomAction(
                    ParloIcons.Trash,
                    stringResource(R.string.feature_messages_delete),
                    onClick = {
                        val deleted = viewModel.deleteSelected()
                        messenger.show(
                            resources.getQuantityString(R.plurals.feature_messages_messages_deleted, deleted, deleted),
                            undoLabel,
                            viewModel::undoDelete,
                        )
                    },
                    // Only the messaging app may delete; otherwise the messages would come back.
                    enabled = count > 0 && state.isDefault,
                    color = MaterialTheme.colorScheme.error,
                ),
            ),
        )
    }

    if (scheduling) {
        ScheduleSheet(
            onDismiss = { scheduling = false },
            onPick = { at -> if (viewModel.schedule(draft.text.toString(), at)) draft.edit { replace(0, length, "") } },
        )
    }
    scheduledOptions?.let { id ->
        ScheduledOptionsSheet(
            onDismiss = { scheduledOptions = null },
            onSendNow = { viewModel.sendScheduledNow(id) },
            onDelete = { viewModel.cancelScheduled(id) },
        )
    }
    details?.let { message ->
        MessageDetailsSheet(message, state.sims, onDismiss = { details = null })
    }
}

private enum class ComposerMode { Compose, NotDefault, NoReply }

private fun dateTimeText(context: android.content.Context, millis: Long): String =
    android.text.format.DateUtils.formatDateTime(
        context,
        millis,
        android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME,
    )

/** Puts [text] back in the composer: as it is when empty, otherwise before what was typed since. */
private fun androidx.compose.foundation.text.input.TextFieldState.putBack(text: String) {
    if (text.isEmpty()) return
    edit { if (length == 0) replace(0, 0, text) else replace(0, 0, text + "\n") }
}

/** A banner over a chat whose messages look like a scam, with Block and a way to dismiss it. */
@Composable
private fun ScamWarning(visible: Boolean, canBlock: Boolean, onBlock: () -> Unit, onDismiss: () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
        exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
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

private fun MessageNotSent.Reason.message(): Int = when (this) {
    MessageNotSent.Reason.NotDefaultApp -> R.string.feature_messages_not_sent_not_default
    MessageNotSent.Reason.TooLarge -> R.string.feature_messages_not_sent_too_large
    MessageNotSent.Reason.AttachmentUnreadable -> R.string.feature_messages_not_sent_unreadable
    MessageNotSent.Reason.Failed -> R.string.feature_messages_not_sent_failed
}

@Composable
private fun ConversationTopBar(
    state: ConversationUiState,
    onBack: () -> Unit,
    onCall: () -> Unit,
    onOpenContact: () -> Unit,
    onAddContact: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleBlock: () -> Unit,
    onDeleteAll: () -> Unit,
) {
    val person = state.people.singleOrNull()
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ParloBackButton(onBack)
        if (state.isGroup) {
            GroupAvatar(size = 40.dp)
        } else {
            Avatar(name = person?.name, photoUri = person?.photoUri, size = 40.dp)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
            Text(
                state.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            val subtitle = when {
                state.isGroup -> pluralStringResource(
                    R.plurals.feature_messages_people,
                    state.people.size,
                    state.people.size,
                )

                person?.name != null -> person.number

                else -> null
            }
            AnimatedVisibility(
                visible = subtitle != null,
                enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
                exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
            ) {
                Text(
                    subtitle.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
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

@Composable
private fun MessageList(
    messages: List<Message>,
    people: List<io.github.alokdebnath.parlo.core.model.CallerInfo>,
    isGroup: Boolean,
    selected: Set<io.github.alokdebnath.parlo.core.model.MessageKey>,
    selecting: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onToggle: (io.github.alokdebnath.parlo.core.model.MessageKey) -> Unit,
    onRetry: (io.github.alokdebnath.parlo.core.model.MessageKey) -> Unit,
    onDownload: (io.github.alokdebnath.parlo.core.model.MessageKey) -> Unit,
    scheduled: List<ScheduledMessage>,
    onScheduledClick: (Long) -> Unit,
    hasOlder: Boolean,
    onLoadOlder: () -> Unit,
    starred: Set<io.github.alokdebnath.parlo.core.model.MessageKey>,
    onRemind: (Message, io.github.alokdebnath.parlo.core.messaging.insight.Due) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(messages) { chatRows(messages) }
    // Near the top (the end of this bottom-up list), the next page of older messages loads.
    val nearTop by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - LOAD_OLDER_MARGIN
        }
    }
    LaunchedEffect(nearTop, hasOlder) { if (nearTop && hasOlder) onLoadOlder() }
    val names = remember(people) { people.associate { it.number to (it.name ?: it.number) } }
    LazyColumn(
        state = listState,
        reverseLayout = true,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // Scheduled messages wait below the newest one.
        scheduled.asReversed().forEach { message ->
            item(key = "scheduled-${message.id}", contentType = "scheduled") {
                ScheduledBubble(message, onClick = { onScheduledClick(message.id) }, modifier = Modifier.animateItem())
            }
        }
        // Newest first, drawn from the bottom up.
        for (index in rows.indices.reversed()) {
            when (val row = rows[index]) {
                is ChatRow.Day -> item(key = "day-${row.day}", contentType = "day") {
                    Text(
                        androidx.compose.runtime.key(row.day) { rememberShortDay(row.day) },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).animateItem(),
                    )
                }

                is ChatRow.Bubble -> item(
                    key = "${row.message.key.kind}-${row.message.key.id}",
                    contentType = "bubble",
                ) {
                    MessageBubble(
                        row = row,
                        senderName = if (isGroup && row.message.isIncoming && row.firstInGroup) {
                            names.entries.firstOrNull { samePerson(it.key, row.message.address) }?.value
                                ?: row.message.address
                        } else {
                            null
                        },
                        selecting = selecting,
                        selected = row.message.key in selected,
                        onToggle = { onToggle(row.message.key) },
                        onRetry = { onRetry(row.message.key) },
                        onDownload = { onDownload(row.message.key) },
                        starred = row.message.key in starred,
                        onRemind = { due -> onRemind(row.message, due) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
        if (messages.isEmpty()) {
            item(key = "start", contentType = "start") {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ComposerNotice(text: String, action: String?, onAction: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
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

private const val MAX_ATTACHMENTS = 10
private const val LOAD_OLDER_MARGIN = 5
