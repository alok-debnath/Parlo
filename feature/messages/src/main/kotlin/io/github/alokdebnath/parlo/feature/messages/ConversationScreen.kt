package io.github.alokdebnath.parlo.feature.messages

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.BottomAction
import io.github.alokdebnath.parlo.core.designsystem.component.DeviceCanBlur
import io.github.alokdebnath.parlo.core.designsystem.component.FrostedSurface
import io.github.alokdebnath.parlo.core.designsystem.component.HazeStateHost
import io.github.alokdebnath.parlo.core.designsystem.component.HideTabBar
import io.github.alokdebnath.parlo.core.designsystem.component.LocalBlurEnabled
import io.github.alokdebnath.parlo.core.designsystem.component.ReportContentReady
import io.github.alokdebnath.parlo.core.designsystem.component.SelectionBars
import io.github.alokdebnath.parlo.core.designsystem.component.frostSource
import io.github.alokdebnath.parlo.core.designsystem.component.rememberFrostedSurface
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDayLabel
import io.github.alokdebnath.parlo.core.designsystem.format.rememberTimeOfDay
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.messaging.MessageNotSent
import io.github.alokdebnath.parlo.core.messaging.SmsRole
import io.github.alokdebnath.parlo.core.messaging.insight.Due
import io.github.alokdebnath.parlo.core.model.Message
import io.github.alokdebnath.parlo.core.model.MessageKey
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

/**
 * One conversation, laid out like iMessage: the messages run under a frosted top bar and a frosted
 * composer, so the chat fills the screen. A sent message flies from the field to its bubble, and
 * messages that arrive while the chat is open pop in from their side.
 */
@Composable
fun ConversationScreen(
    key: ConversationKey,
    onBack: () -> Unit,
    onOpenContact: (contactId: Long) -> Unit,
    onAddContact: (number: String) -> Unit,
    /** Opens a new message holding [draft] and the attachments' content URIs, to pick who gets it. */
    onForward: (draft: String?, attachments: List<String>) -> Unit,
    viewModel: ConversationViewModel = hiltViewModel<ConversationViewModel, ConversationViewModel.Factory>(
        key = "conversation-${key.threadId}",
    ) { it.create(key.threadId) },
) {
    HideTabBar()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReportContentReady(!state.loading)
    val context = LocalContext.current
    val resources = LocalResources.current
    val density = LocalDensity.current
    val messenger = rememberMessenger()
    val undoLabel = stringResource(R.string.feature_messages_undo)
    val copyText: (String) -> Unit = { text ->
        ExternalActions.copy(context, "message", text)
        // Android 13+ confirms a copy itself.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            messenger.show(resources.getString(R.string.feature_messages_copied))
        }
    }
    val draft = rememberTextFieldState(key.draft.orEmpty())
    var scheduling by rememberSaveable { mutableStateOf(false) }
    var scamDismissed by rememberSaveable { mutableStateOf(false) }
    var scheduledOptions by rememberSaveable { mutableStateOf<Long?>(null) }
    var details by remember { mutableStateOf<Message?>(null) }
    var selectingText by remember { mutableStateOf<String?>(null) }
    var held by remember { mutableStateOf<HeldBubble?>(null) }
    val holdProgress = remember { Animatable(0f) }
    var choosingTheme by rememberSaveable { mutableStateOf(false) }
    val bubbleColors = chatBubbleColors(state.theme)
    val textScale = rememberChatTextScale(viewModel)
    val flight = remember { MessageFlight() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // The bars float over the chat; the list keeps clear of them by their measured heights.
    var topHeight by remember { mutableIntStateOf(0) }
    var bottomHeight by remember { mutableIntStateOf(0) }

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
            viewModel.draft()?.let { saved -> draft.edit { if (length == 0) replace(0, length, saved) } }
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
    val imagesAndVideos = remember { PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo) }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        viewModel.addAttachments(it)
    }
    // A message held after Send can be taken back for its few seconds.
    LaunchedEffect(viewModel) {
        viewModel.heldMessages.collect { held ->
            messenger.show(
                resources.getQuantityString(R.plurals.feature_messages_sending_in, held.seconds, held.seconds),
                undoLabel,
            ) {
                scope.launch { if (viewModel.undoSend(held)) draft.putBack(held.text) }
            }
        }
    }
    // A message that didn't go comes back to the composer, with a word on why.
    LaunchedEffect(viewModel) {
        viewModel.sendFailures.collect { failure ->
            flight.cancel()
            draft.putBack(failure.text)
            viewModel.restore(failure)
            messenger.show(resources.getString(failure.reason.message()))
        }
    }
    // A new message brings the chat to the bottom: always for one of mine, and for one arriving
    // while the newest messages are in view (not while reading further up).
    val newest = state.messages.lastOrNull()
    LaunchedEffect(newest?.key, state.scheduled.size) {
        if (newest == null) return@LaunchedEffect
        if (!newest.isIncoming || listState.firstVisibleItemIndex <= NEAR_BOTTOM) listState.animateScrollToItem(0)
    }

    val blurs = DeviceCanBlur && LocalBlurEnabled.current
    val blurPx = with(density) { HELD_BLUR.toPx() }
    Box(Modifier.fillMaxSize()) {
        // The chat blurs (where the phone can) and dims while a message is held.
        HazeStateHost(
            Modifier.fillMaxSize().graphicsLayer {
                val radius = blurPx * holdProgress.value.coerceIn(0f, 1f)
                renderEffect = if (blurs && radius > 0f) BlurEffect(radius, radius, TileMode.Decal) else null
            },
        ) {
            MessageList(
                state = state,
                listState = listState,
                flight = flight,
                // Read while the list lays out, not here: the bars' heights change on every frame of
                // the keyboard, and the screen needn't redraw for that.
                contentPadding = remember(density) {
                    BarPadding(density, top = { topHeight }, bottom = { bottomHeight })
                },
                onToggle = viewModel::toggleSelected,
                onHold = { row, bounds ->
                    if (held == null) held = HeldBubble(row, bounds)
                },
                heldKey = held?.row?.message?.key,
                mineColors = bubbleColors,
                onRetry = viewModel::resend,
                onDownload = viewModel::download,
                onScheduledClick = { id ->
                    // A message held after Send is taken back with one tap; a scheduled one offers options.
                    if (state.scheduled.firstOrNull { it.id == id }?.held == true) {
                        scope.launch { viewModel.takeBack(id)?.let { draft.putBack(it) } }
                    } else {
                        scheduledOptions = id
                    }
                },
                onRemind = { due ->
                    scope.launch {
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
                onLoadOlder = viewModel::loadOlder,
                textScale = textScale,
                // An opaque page inside the blurred source: the frosted bars then blur the chat over
                // the page, and nothing sharp shows through them.
                modifier = Modifier.fillMaxSize().frostSource().background(MaterialTheme.colorScheme.background),
            )
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { topHeight = it.height }
                    .then(rememberFrostedSurface(MaterialTheme.colorScheme.background, FrostedSurface.Popup)),
            ) {
                ChatTopBar(
                    state = state,
                    onBack = onBack,
                    onCall = viewModel::call,
                    onOpenContact = { state.people.singleOrNull()?.contactId?.let(onOpenContact) },
                    onAddContact = { state.people.singleOrNull()?.number?.let(onAddContact) },
                    onToggleMute = { viewModel.setMuted(!state.muted) },
                    onToggleBlock = { viewModel.setBlocked(!state.blocked) },
                    onChatTheme = { choosingTheme = true },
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
                    visible = remember(state.messages, state.people, state.notSpam, state.peopleResolved) {
                        state.looksLikeScam
                    } && !scamDismissed,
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
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { bottomHeight = it.height }
                    .then(rememberFrostedSurface(MaterialTheme.colorScheme.background, FrostedSurface.Popup))
                    .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
            ) {
                WithBubbleAccent(bubbleColors) {
                    ChatComposer(
                        state = state,
                        draft = draft,
                        onSend = { from ->
                            val text = draft.text.toString()
                            val existing = state.messages.mapTo(HashSet<Any>()) { it.key }
                            // A message held to be taken back shows as a waiting bubble, not a flight.
                            val atOnce = viewModel.sendsAtOnce()
                            if (viewModel.send(text)) {
                                if (atOnce && state.attachments.isEmpty()) flight.launch(text, from, existing)
                                draft.edit { replace(0, length, "") }
                            }
                        },
                        onSchedule = { scheduling = true },
                        onAddMedia = { pickMedia.launch(imagesAndVideos) },
                        onAddFile = { pickFile.launch(arrayOf("*/*")) },
                        onSetUp = { SmsRole.requestIntent(context)?.let(roleRequest::launch) },
                        viewModel = viewModel,
                    )
                }
            }
            FlyingMessage(flight, bubbleColors)
        }

        SelectionBars(
            visible = state.selecting,
            title = pluralStringResource(
                R.plurals.feature_messages_selected_messages,
                state.selected.size,
                state.selected.size,
            ),
            allSelected = state.selected.isNotEmpty() && state.selected.size == state.messages.size,
            onToggleAll = {
                if (state.selected.size == state.messages.size) viewModel.clearSelection() else viewModel.selectAll()
            },
            onCancel = viewModel::clearSelection,
            actions = selectionActions(
                state = state,
                viewModel = viewModel,
                onDetails = { details = it },
                onForward = onForward,
                onCopied = {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        messenger.show(resources.getString(R.string.feature_messages_copied))
                    }
                },
                onDeleted = { deleted ->
                    messenger.show(
                        resources.getQuantityString(R.plurals.feature_messages_messages_deleted, deleted, deleted),
                        undoLabel,
                        viewModel::undoDelete,
                    )
                },
            ),
        )
        held?.let { target ->
            val message = target.row.message
            val chosen = listOf(message)
            MessageActionOverlay(
                held = target,
                progress = holdProgress,
                actions = messageActions(
                    message = message,
                    starred = message.key in state.starred,
                    canDelete = state.isDefault,
                    onForward = { forwardDraft(chosen).let { (text, uris) -> onForward(text, uris) } },
                    onCopy = { copyText(message.body) },
                    onSelectText = { selectingText = message.body },
                    onStar = { viewModel.toggleStar(chosen) },
                    onDetails = { details = message },
                    onSelect = { viewModel.toggleSelected(message.key) },
                    onDelete = {
                        viewModel.delete(setOf(message.key))
                        messenger.show(
                            resources.getQuantityString(R.plurals.feature_messages_messages_deleted, 1, 1),
                            undoLabel,
                            viewModel::undoDelete,
                        )
                    },
                ),
                onClosed = { held = null },
            ) { lift ->
                CompositionLocalProvider(LocalChatTextScale provides textScale.live) {
                    MessageBubble(
                        row = target.row,
                        senderName = null,
                        selecting = false,
                        selected = false,
                        onToggle = {},
                        onRetry = {},
                        onDownload = {},
                        starred = message.key in state.starred,
                        mineColors = bubbleColors,
                        lift = lift,
                    )
                }
            }
        }
    }
    if (choosingTheme) {
        ChatThemeSheet(
            selected = state.theme,
            onPick = viewModel::setTheme,
            onDismiss = { choosingTheme = false },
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
    selectingText?.let { text -> SelectTextSheet(text, onCopy = copyText, onDismiss = { selectingText = null }) }
    details?.let { message -> MessageDetailsSheet(message, state.sims, onDismiss = { details = null }) }
}

/** The composer, or in its place why there is none: Parlo isn't the messaging app, or the sender takes no replies. */
@Composable
private fun ChatComposer(
    state: ConversationUiState,
    draft: TextFieldState,
    onSend: (androidx.compose.ui.geometry.Rect) -> Unit,
    onSchedule: () -> Unit,
    onAddMedia: () -> Unit,
    onAddFile: () -> Unit,
    onSetUp: () -> Unit,
    viewModel: ConversationViewModel,
) {
    val simpleCharacters by viewModel.simpleCharacters.collectAsStateWithLifecycle()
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
                onAddMedia = onAddMedia,
                onAddFile = onAddFile,
                onRemoveAttachment = viewModel::removeAttachment,
                onSend = onSend,
                onSchedule = onSchedule,
                onAttach = viewModel::addAttachments,
                onVoiceMessage = viewModel::sendVoice,
                simpleCharacters = simpleCharacters,
                quickReplies = state.quickReplies,
                onQuickReply = { reply -> draft.edit { replace(0, length, reply) } },
            )

            ComposerMode.NotDefault -> ComposerNotice(
                text = stringResource(R.string.feature_messages_not_default_message),
                action = stringResource(R.string.feature_messages_setup_action),
                onAction = onSetUp,
            )

            ComposerMode.NoReply -> ComposerNotice(
                text = stringResource(
                    R.string.feature_messages_no_reply,
                ),
                action = null,
                onAction = {
                },
            )
        }
    }
}

@Composable
private fun selectionActions(
    state: ConversationUiState,
    viewModel: ConversationViewModel,
    onDetails: (Message?) -> Unit,
    onForward: (draft: String?, attachments: List<String>) -> Unit,
    onCopied: () -> Unit,
    onDeleted: (Int) -> Unit,
): List<BottomAction> {
    val context = LocalContext.current
    val count = state.selected.size
    val chosen = state.messages.filter { it.key in state.selected }
    val anyUnstarred = chosen.any { it.key !in state.starred }
    val hasText = chosen.any { it.body.isNotEmpty() }
    return listOfNotNull(
        BottomAction(ParloIcons.ListBullets, stringResource(R.string.feature_messages_details), onClick = {
            onDetails(viewModel.selectedMessage())
            viewModel.clearSelection()
        }).takeIf { count == 1 },
        BottomAction(
            if (anyUnstarred) ParloIcons.Star else ParloIcons.StarFill,
            stringResource(if (anyUnstarred) R.string.feature_messages_star else R.string.feature_messages_unstar),
            onClick = viewModel::toggleStarSelected,
            enabled = count > 0,
        ),
        BottomAction(ParloIcons.Copy, stringResource(R.string.feature_messages_copy), onClick = {
            ExternalActions.copy(context, "message", viewModel.selectedText())
            viewModel.clearSelection()
            onCopied()
        }, enabled = hasText),
        BottomAction(ParloIcons.ArrowSquareOut, stringResource(R.string.feature_messages_forward), onClick = {
            forwardDraft(chosen).let { (text, uris) -> onForward(text, uris) }
            viewModel.clearSelection()
        }, enabled = chosen.any { it.body.isNotEmpty() || it.attachments.isNotEmpty() }),
        BottomAction(ParloIcons.ShareNetwork, stringResource(R.string.feature_messages_share), onClick = {
            ExternalActions.share(context, viewModel.selectedText())
            viewModel.clearSelection()
        }, enabled = hasText),
        BottomAction(
            ParloIcons.Trash,
            stringResource(R.string.feature_messages_delete),
            onClick = { onDeleted(viewModel.deleteSelected()) },
            // Only the messaging app may delete; otherwise the messages would come back.
            enabled = count > 0 && state.isDefault,
            color = MaterialTheme.colorScheme.error,
        ),
    )
}

@Composable
private fun MessageList(
    state: ConversationUiState,
    listState: LazyListState,
    flight: MessageFlight,
    contentPadding: PaddingValues,
    onToggle: (MessageKey) -> Unit,
    onHold: (ChatRow.Bubble, Rect) -> Unit,
    heldKey: MessageKey?,
    mineColors: BubbleColors,
    onRetry: (MessageKey) -> Unit,
    onDownload: (MessageKey) -> Unit,
    onScheduledClick: (Long) -> Unit,
    onRemind: (Due) -> Unit,
    onLoadOlder: () -> Unit,
    textScale: ChatTextScale,
    modifier: Modifier = Modifier,
) {
    val messages = state.messages
    val rows = remember(messages) { chatRows(messages) }
    // Messages newer than the moment the chat first showed arrived while it was open: they pop in,
    // once; scrolled away and back, they are simply there.
    var openedAt by remember { mutableStateOf<Long?>(null) }
    val poppedIn = remember { HashSet<MessageKey>() }
    LaunchedEffect(state.loading) { if (!state.loading && openedAt == null) openedAt = System.currentTimeMillis() }
    val newestMine = remember(messages) { messages.lastOrNull { !it.isIncoming }?.key }
    // Near the top (the end of this bottom-up list), the next page of older messages loads.
    val nearTop by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - LOAD_OLDER_MARGIN
        }
    }
    LaunchedEffect(nearTop, state.hasOlder) { if (nearTop && state.hasOlder) onLoadOlder() }
    val names =
        remember(state.people) { state.people.associate { it.number to (it.name ?: displayAddress(it.number)) } }
    CompositionLocalProvider(LocalChatTextScale provides textScale.live) {
        LazyColumn(
            state = listState,
            reverseLayout = true,
            modifier = modifier.pinchToZoomText(textScale.live::value, textScale::pinch, textScale::pinchEnded),
            contentPadding = contentPadding,
        ) {
            // Scheduled messages wait below the newest one.
            state.scheduled.asReversed().forEach { message ->
                item(key = "scheduled-${message.id}", contentType = "scheduled") {
                    ScheduledBubble(
                        message,
                        onClick = { onScheduledClick(message.id) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            // Newest first, drawn from the bottom up.
            for (index in rows.indices.reversed()) {
                when (val row = rows[index]) {
                    is ChatRow.Stamp -> item(key = "stamp-${row.millis}", contentType = "stamp") {
                        TimeStamp(row, Modifier.animateItem())
                    }

                    is ChatRow.Bubble -> item(
                        key = "${row.message.key.kind}-${row.message.key.id}",
                        contentType = "bubble",
                    ) {
                        val message = row.message
                        val entering = remember {
                            openedAt?.let { message.dateMillis > it } == true &&
                                poppedIn.add(message.key)
                        }
                        MessageBubble(
                            row = row,
                            senderName = senderName(row, state.isGroup, names),
                            selecting = state.selecting,
                            selected = message.key in state.selected,
                            onToggle = { onToggle(message.key) },
                            onHold = { bounds -> onHold(row, bounds) },
                            hidden = message.key == heldKey,
                            mineColors = mineColors,
                            onRetry = { onRetry(message.key) },
                            onDownload = { onDownload(message.key) },
                            starred = message.key in state.starred,
                            onRemind = onRemind,
                            newestMine = message.key == newestMine,
                            entering = entering,
                            flight = flight,
                            // A deleted message fades and its gap closes briskly, not at a drift.
                            modifier = Modifier.animateItem(
                                fadeOutSpec = ParloMotion.press(),
                                placementSpec = ParloMotion.standard(),
                            ),
                        )
                    }
                }
            }
            if (messages.isEmpty()) item(key = "start", contentType = "start") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** The actions of a held message's menu; only those that apply to it. */
@Composable
private fun messageActions(
    message: Message,
    starred: Boolean,
    canDelete: Boolean,
    onForward: () -> Unit,
    onCopy: () -> Unit,
    onSelectText: () -> Unit,
    onStar: () -> Unit,
    onDetails: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
): List<MessageAction> = listOfNotNull(
    MessageAction(ParloIcons.ArrowSquareOut, stringResource(R.string.feature_messages_forward), onForward)
        .takeIf { message.body.isNotEmpty() || message.attachments.isNotEmpty() },
    MessageAction(ParloIcons.Copy, stringResource(R.string.feature_messages_copy), onCopy)
        .takeIf { message.body.isNotEmpty() },
    MessageAction(ParloIcons.TextSelection, stringResource(R.string.feature_messages_select_text), onSelectText)
        .takeIf { message.body.isNotEmpty() },
    MessageAction(
        if (starred) ParloIcons.StarFill else ParloIcons.Star,
        stringResource(if (starred) R.string.feature_messages_unstar else R.string.feature_messages_star),
        onStar,
    ),
    MessageAction(ParloIcons.ListBullets, stringResource(R.string.feature_messages_details), onDetails),
    MessageAction(ParloIcons.CheckCircle, stringResource(R.string.feature_messages_select_more), onSelect),
    // Only the messaging app may delete; otherwise the message would come back.
    MessageAction(ParloIcons.Trash, stringResource(R.string.feature_messages_delete), onDelete, destructive = true)
        .takeIf { canDelete },
)

/** What forwarding [messages] (oldest first) puts in the new message: their texts, and their files' content URIs. */
internal fun forwardDraft(messages: List<Message>): Pair<String?, List<String>> = messages
    .map { it.body }.filter { it.isNotEmpty() }.joinToString("\n").ifEmpty { null } to
    messages.flatMap { message -> message.attachments.map { it.uri } }.distinct()

private fun senderName(row: ChatRow.Bubble, group: Boolean, names: Map<String, String>): String? {
    if (!group || !row.message.isIncoming || !row.firstInGroup) return null
    return names.entries.firstOrNull { samePerson(it.key, row.message.address) }?.value
        ?: displayAddress(row.message.address)
}

/** "Today 4:21 PM", as iMessage heads a day or a quiet spell: the day in bold, the time after it. */
@Composable
private fun TimeStamp(row: ChatRow.Stamp, modifier: Modifier = Modifier) {
    val time = rememberTimeOfDay(row.millis)
    val day = key(row.millis) { rememberDayLabel(row.millis.toLocalDate()) }
    val text = buildAnnotatedString {
        if (row.newDay) {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(day) }
            append(" ")
        }
        append(time)
    }
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
    )
}

private enum class ComposerMode { Compose, NotDefault, NoReply }

/**
 * The list's padding: clear of the floating bars, whose heights [top] and [bottom] are read only
 * when the list measures, so a change (the keyboard sliding in) relays out the list and nothing more.
 */
private class BarPadding(private val density: Density, private val top: () -> Int, private val bottom: () -> Int) :
    PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection) = SIDE

    override fun calculateRightPadding(layoutDirection: LayoutDirection) = SIDE

    override fun calculateTopPadding() = with(density) { top().toDp() } + GAP

    override fun calculateBottomPadding() = with(density) { bottom().toDp() } + GAP

    private companion object {
        val SIDE = 8.dp
        val GAP = 8.dp
    }
}

private fun dateTimeText(context: android.content.Context, millis: Long): String =
    android.text.format.DateUtils.formatDateTime(
        context,
        millis,
        android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME,
    )

/** Puts [text] back in the composer: as it is when empty, otherwise before what was typed since. */
private fun TextFieldState.putBack(text: String) {
    if (text.isEmpty()) return
    edit { if (length == 0) replace(0, 0, text) else replace(0, 0, text + "\n") }
}

private fun MessageNotSent.Reason.message(): Int = when (this) {
    MessageNotSent.Reason.NotDefaultApp -> R.string.feature_messages_not_sent_not_default
    MessageNotSent.Reason.TooLarge -> R.string.feature_messages_not_sent_too_large
    MessageNotSent.Reason.AttachmentUnreadable -> R.string.feature_messages_not_sent_unreadable
    MessageNotSent.Reason.Failed -> R.string.feature_messages_not_sent_failed
}

private const val MAX_ATTACHMENTS = 10
private const val LOAD_OLDER_MARGIN = 5

/** Within this many items of the bottom, a new message scrolls the chat to show it. */
private const val NEAR_BOTTOM = 2

/**
 * The chat's text size: [live] follows the fingers while pinching, [pinchEnded] keeps it. It follows
 * the saved size when that changes (the setting, or another screen) except while pinching.
 */
@Stable
internal class ChatTextScale(private val save: (Float) -> Unit, initial: Float) {
    val live = mutableFloatStateOf(initial)
    private var pinching = false
    private var lastSaved = initial

    /** A size sent to be saved that has not come back yet; echoes of older sizes must not pull the text back. */
    private var pendingSave: Float? = null

    fun pinch(scale: Float) {
        pinching = true
        live.floatValue = scale
    }

    fun pinchEnded(scale: Float) {
        pinching = false
        live.floatValue = scale
        // Saving the size already stored changes nothing, so nothing would ever echo to clear it.
        pendingSave = scale.takeIf { it != lastSaved }
        save(scale)
    }

    suspend fun follow(saved: Float) {
        lastSaved = saved
        pendingSave?.let { pending ->
            if (saved == pending) pendingSave = null
            return
        }
        if (!pinching) {
            animate(live.floatValue, saved, animationSpec = ParloMotion.gentle()) { value, _ ->
                if (!pinching) live.floatValue = value
            }
        }
    }
}

@Composable
private fun rememberChatTextScale(viewModel: ConversationViewModel): ChatTextScale {
    val saved by viewModel.textScale.collectAsStateWithLifecycle()
    val scale = remember(viewModel) { ChatTextScale(viewModel::setTextScale, saved) }
    LaunchedEffect(saved) { scale.follow(saved) }
    return scale
}

private val HELD_BLUR = 18.dp
