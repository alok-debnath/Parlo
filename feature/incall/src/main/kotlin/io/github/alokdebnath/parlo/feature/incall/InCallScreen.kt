package io.github.alokdebnath.parlo.feature.incall

import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.CallMerge
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.Dialpad
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloMenu
import io.github.alokdebnath.parlo.core.designsystem.component.RoundAction
import io.github.alokdebnath.parlo.core.designsystem.component.callBackdrop
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRed
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRedOnDark
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.CallCapability
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.CallStyle
import io.github.alokdebnath.parlo.core.model.DisconnectReason
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.recording.ActiveAssistance
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import kotlinx.coroutines.delay

private const val ENDED_SCREEN_MILLIS = 1_500L

/** Room under the avatar, kept on the live screen too so the avatar doesn't move when the call ends. */
private val DURATION_SLOT = 40.dp
private const val TIMER_KEY = "timer"
private const val RECORDING_NOTICE_MILLIS = 4_000L

@Composable
internal fun InCallScreen(onFinished: () -> Unit, viewModel: InCallViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val baseScheme = MaterialTheme.colorScheme
    // Always dark: buttons are frosted white over the Aurora background.
    val scheme = remember(baseScheme) {
        baseScheme.copy(
            background = Color.Transparent,
            surface = Color(0xFF101318),
            // Opaque, for menus over the frosted buttons.
            surfaceContainerHighest = Color(0xFF23272F),
            // A dark veil under the buttons keeps their labels readable.
            surfaceContainer = Color.Black.copy(alpha = 0.28f),
            surfaceContainerHigh = Color.White.copy(alpha = 0.16f),
            onSurface = Color.White,
            onSurfaceVariant = Color.White.copy(alpha = 0.8f),
        )
    }
    MaterialTheme(colorScheme = scheme) {
        Box(Modifier.fillMaxSize().callBackdrop()) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Transparent,
                contentColor = scheme.onSurface,
            ) {
                CallContent(state, viewModel, onFinished)
            }
        }
    }
}

/** Which of the call screens is showing; the screens cross-fade into each other. */
private sealed interface CallScreen {
    data class Assistant(val call: OngoingCall, val assistance: ActiveAssistance) : CallScreen

    data class Incoming(val call: OngoingCall) : CallScreen

    data class Active(val call: OngoingCall, val waiting: OngoingCall?) : CallScreen

    data class Ended(val call: OngoingCall?) : CallScreen
}

private fun InCallUiState.screen(): CallScreen {
    val incoming = calls.incoming
    val foreground = calls.foreground ?: calls.held
    // Once the assistant takes a call, show its screen right away, even while the call is
    // still connecting, so "Take a message" can't be tapped twice.
    val assisted = assisting?.let { calls.call(it.callId) }
    return when {
        assisted != null && assisting != null -> CallScreen.Assistant(assisted, assisting)
        incoming != null && foreground == null -> CallScreen.Incoming(incoming)
        foreground != null -> CallScreen.Active(foreground, incoming)
        else -> CallScreen.Ended(lastCall)
    }
}

@Composable
private fun CallContent(state: InCallUiState, viewModel: InCallViewModel, onFinished: () -> Unit) {
    // The ended screen stays up while a finger is on the screen.
    var touching by remember { mutableStateOf(false) }
    AnimatedContent(
        targetState = state.screen(),
        modifier = Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    touching = event.changes.any { it.pressed }
                }
            }
        },
        contentKey = { it::class },
        transitionSpec = {
            if (initialState is CallScreen.Active && targetState is CallScreen.Ended) {
                // The ended screen shares the call's layout: a plain cross-fade keeps the caller's
                // name and picture still instead of doubling them at two scales.
                fadeIn(ParloMotion.gentle()) togetherWith fadeOut(ParloMotion.standard())
            } else {
                (fadeIn(ParloMotion.gentle()) + scaleIn(ParloMotion.gentle(), initialScale = 0.96f)) togetherWith
                    (fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 1.02f))
            }
        },
        label = "call screen",
    ) { screen ->
        when (screen) {
            is CallScreen.Assistant -> AssistantCall(screen.call, screen.assistance, state, viewModel)

            is CallScreen.Incoming -> when (state.settings.callStyle) {
                CallStyle.OneUi -> IncomingCall(screen.call, state, viewModel)
                CallStyle.Classic -> ClassicIncomingCall(screen.call, state, viewModel)
            }

            is CallScreen.Active -> ActiveCall(screen.call, screen.waiting, state, viewModel)

            is CallScreen.Ended -> screen.call?.let { EndedCall(it, state, viewModel) }
        }
    }
    // Close shortly after the last call ends; a new call arriving meanwhile cancels this.
    val ended = state.screen() is CallScreen.Ended
    LaunchedEffect(ended, touching, state.dialing) {
        if (ended && !touching && !state.dialing) {
            delay(ENDED_SCREEN_MILLIS)
            onFinished()
        }
    }
}

@Composable
internal fun CallerHeader(call: OngoingCall, state: InCallUiState, status: String, modifier: Modifier = Modifier) {
    val caller = state.caller(call)
    val conferenceSize = if (call.isConference) state.calls.childrenOf(call).size else 0
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp).animateContentSize(ParloMotion.standard()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        call.account?.let { account ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Filled.SimCard, contentDescription = null, modifier = Modifier.size(14.dp))
                Text(account.label, style = MaterialTheme.typography.labelMedium)
            }
        }
        val isTimer = call.state == CallState.Active && !call.isEmergency
        val statusText = if (call.isEmergency) stringResource(R.string.feature_incall_emergency) else status
        AnimatedContent(
            targetState = statusText,
            transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
            label = "caller status",
        ) { text ->
            Text(
                text = text,
                style = if (isTimer) {
                    ParloThemeExtras.typography.numberDisplay
                } else {
                    MaterialTheme.typography.titleMedium
                },
                color = if (call.isEmergency) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        Text(
            text = callTitle(call, caller, conferenceSize),
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        callSubtitle(call, caller, conferenceSize)?.let {
            Text(
                text = it,
                style = ParloThemeExtras.typography.number,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The small line at the top of the call screen: the SIM, then a phone icon with the running
 * timer (or what the call is doing before it connects) and, while recording, a red "REC" timer.
 */
@Composable
internal fun CallStatusLine(
    call: OngoingCall,
    recordingSince: Long? = null,
    /** Room kept free at both ends, e.g. for the ⋮ button on the same line. */
    sideClearance: Dp = 52.dp,
) {
    Row(
        modifier = Modifier.padding(horizontal = sideClearance),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val style = ParloThemeExtras.typography.number.copy(fontSize = 14.sp)
        call.account?.let { account ->
            Icon(Icons.Filled.SimCard, contentDescription = null, tint = muted, modifier = Modifier.size(14.dp))
            Text(
                account.label,
                style = MaterialTheme.typography.labelLarge,
                color = muted,
                modifier = Modifier.padding(start = 4.dp, end = 10.dp),
            )
        }
        if (call.isEmergency) {
            Text(
                stringResource(R.string.feature_incall_emergency),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            Icon(Icons.Outlined.Call, contentDescription = null, tint = muted, modifier = Modifier.size(14.dp))
            // Cross-fades when the call changes state; the running timer itself just ticks. The
            // status is read inside the content, so only this Text recomposes every second.
            AnimatedContent(
                targetState = StatusKey(call.state, call.disconnectReason),
                // The running timer just ticks; other changes ("Calling…" to "00:01") cross-fade.
                contentKey = { key -> if (key.state == CallState.Active) TIMER_KEY else key },
                transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                label = "status",
            ) { key ->
                Text(
                    callStatus(call.copy(state = key.state, disconnectReason = key.reason)),
                    style = style,
                    color = muted,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
        var since by remember { mutableLongStateOf(recordingSince ?: 0L) }
        if (recordingSince != null) since = recordingSince
        AnimatedVisibility(
            visible = recordingSince != null,
            enter = fadeIn(ParloMotion.standard()) + expandHorizontally(ParloMotion.standard()),
            exit = fadeOut(ParloMotion.standard()) + shrinkHorizontally(ParloMotion.standard()),
        ) {
            RecordingTimer(since, style)
        }
    }
}

private data class StatusKey(val state: CallState, val reason: DisconnectReason?)

/** " / ● REC 00:12", the dot pulsing gently. */
@Composable
private fun RecordingTimer(sinceMillis: Long, style: androidx.compose.ui.text.TextStyle) {
    val pulse by rememberInfiniteTransition(label = "rec").animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dot",
    )
    val recording = stringResource(R.string.feature_incall_recording)
    // Light text means a dark background: use the brighter red there, the deeper one on light.
    val red = if (MaterialTheme.colorScheme.onSurface.luminance() > 0.5f) ParloRedOnDark else ParloRed
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = recording },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "  /  ",
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            Modifier
                .size(7.dp)
                .graphicsLayer { alpha = pulse }
                .background(red, CircleShape),
        )
        Text(
            stringResource(R.string.feature_incall_rec) + " " + rememberElapsed(sinceMillis),
            style = style,
            color = red,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

/** The caller's name, large, and the number with its label under it. */
@Composable
internal fun CallTitle(call: OngoingCall, state: InCallUiState) {
    val caller = state.caller(call)
    val conferenceSize = if (call.isConference) state.calls.childrenOf(call).size else 0
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp).animateContentSize(ParloMotion.standard()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = callTitle(call, caller, conferenceSize),
            style = MaterialTheme.typography.displaySmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        callSubtitle(call, caller, conferenceSize)?.let {
            Text(
                text = it,
                style = ParloThemeExtras.typography.number,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ActiveCall(call: OngoingCall, waiting: OngoingCall?, state: InCallUiState, viewModel: InCallViewModel) {
    var showKeypad by rememberSaveable { mutableStateOf(false) }
    var showAudio by rememberSaveable { mutableStateOf(false) }
    var showConference by rememberSaveable { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    val audio = state.calls.audio
    val held = state.calls.held?.takeIf { it.id != call.id }
    val caller = state.caller(call)
    val recordingSince = state.recordingStartedAt.takeIf { state.recordingCallId == call.id }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // Keep the last held call while the banner animates away.
        var lastHeld by remember { mutableStateOf(held) }
        if (held != null) lastHeld = held
        AnimatedVisibility(
            visible = held != null,
            enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
        ) {
            lastHeld?.let { HeldBanner(it, state, onSwap = viewModel::swap) }
        }
        val menuEntries = callMenuEntries(call, held, state, onShowConference = { showConference = true }, viewModel)
        // The header: status row, then name and number. The button sits at its top end and the
        // menu is anchored at its bottom end, so the popup opens under the header.
        Box(Modifier.fillMaxWidth()) {
            Column {
                Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(48.dp), contentAlignment = Alignment.Center) {
                    CallStatusLine(call, recordingSince)
                }
                Spacer(Modifier.height(24.dp))
                CallTitle(call, state)
            }
            Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp).height(48.dp)) {
                CallMenuButton(menuEntries.isNotEmpty()) { showMenu = true }
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(end = 4.dp)) {
                ParloMenu(
                    expanded = showMenu,
                    onDismiss = { showMenu = false },
                    entries = menuEntries,
                    // Opaque: the call screen's own surfaces are see-through.
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = showKeypad,
                transitionSpec = {
                    (fadeIn(ParloMotion.standard()) + slideInVertically(ParloMotion.standard()) { it / 6 }) togetherWith
                        (fadeOut(ParloMotion.standard()) + slideOutVertically(ParloMotion.standard()) { it / 6 })
                },
                label = "keypad",
            ) { keypad ->
                if (keypad) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            typed,
                            style = ParloThemeExtras.typography.numberLarge,
                            maxLines = 1,
                            overflow = TextOverflow.StartEllipsis,
                        )
                        Dialpad(
                            onKey = { digit ->
                                typed += digit
                                viewModel.playDtmf(call, digit)
                            },
                            onKeyUp = { viewModel.stopDtmf(call) },
                            showLetters = false,
                        )
                    }
                } else {
                    // The slot under the avatar is where the ended screen shows the duration.
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (!call.isConference) Avatar(name = caller.name, photoUri = caller.photoUri, size = 112.dp)
                        Spacer(Modifier.height(DURATION_SLOT))
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = waiting != null && !showKeypad,
                enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy(), initialScale = 0.9f),
                exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.95f),
            ) {
                var lastWaiting by remember { mutableStateOf(waiting) }
                if (waiting != null) lastWaiting = waiting
                lastWaiting?.let { CallWaitingCard(it, state, viewModel) }
            }
        }

        RecordingNotice(viewModel)

        CallPanel(
            call = call,
            state = state,
            keypadShown = showKeypad,
            onToggleKeypad = { showKeypad = !showKeypad },
            onShowAudio = { showAudio = true },
            viewModel = viewModel,
        )
    }

    if (showAudio) AudioRouteSheet(audio, onSelect = viewModel::setRoute, onDismiss = { showAudio = false })
    // The sheet only opens for a conference; once open it closes itself when the conference ends.
    var conferenceOpened by remember { mutableStateOf(false) }
    if (showConference && (call.isConference || conferenceOpened)) {
        LaunchedEffect(Unit) { conferenceOpened = true }
        ConferenceSheet(
            children = state.calls.childrenOf(call),
            callerOf = state::caller,
            conferenceActive = call.isConference,
            onSeparate = viewModel::separate,
            onRemove = viewModel::hangUp,
            onDismiss = {
                showConference = false
                conferenceOpened = false
            },
        )
    } else if (showConference) {
        LaunchedEffect(Unit) { showConference = false }
    }
    if (call.state == CallState.SelectingAccount && state.accounts.isNotEmpty()) {
        AccountSheet(
            accounts = state.accounts,
            onSelect = { account, remember -> viewModel.selectAccount(call, account, remember) },
            onDismiss = { viewModel.hangUp(call) },
        )
    }
    PostDialDialog(call.postDialWait) { viewModel.continuePostDial(call, it) }
}

/** Why recording failed, shown for a few seconds above the buttons. */
@Composable
private fun ColumnScope.RecordingNotice(viewModel: InCallViewModel) {
    var notice by remember { mutableStateOf<String?>(null) }
    val haptics = rememberHaptics()
    LaunchedEffect(viewModel) {
        viewModel.recordingErrors.collect {
            haptics.reject()
            notice = it
        }
    }
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(RECORDING_NOTICE_MILLIS)
            notice = null
        }
    }
    var lastNotice by remember { mutableStateOf("") }
    notice?.let { lastNotice = it }
    AnimatedVisibility(
        visible = notice != null,
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 32.dp, vertical = 12.dp),
        enter = fadeIn(ParloMotion.standard()) + expandVertically(ParloMotion.standard()),
        exit = fadeOut(ParloMotion.standard()) + shrinkVertically(ParloMotion.standard()),
    ) {
        Text(
            lastNotice,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** What the ⋮ menu lists: everything that isn't one of the six buttons. */
@Composable
private fun callMenuEntries(
    call: OngoingCall,
    held: OngoingCall?,
    state: InCallUiState,
    onShowConference: () -> Unit,
    viewModel: InCallViewModel,
): List<MenuEntry> {
    val context = LocalContext.current
    val canHold = CallCapability.Hold in call.capabilities || call.state == CallState.Holding
    val holding = call.state == CallState.Holding
    val recording = state.recordingCallId == call.id
    val contactId = state.caller(call).contactId
    val canRecord = state.canRecord
    val resources = LocalResources.current
    val showConference by rememberUpdatedState(onShowConference)
    // Rebuilt only when what it shows changes, not on every timer tick.
    val keys = arrayOf(call.id, call.state, call.capabilities, call.number, call.isConference, held?.id)
    return remember(*keys, canRecord, recording, contactId, resources) {
        buildList {
            if (canRecord) {
                add(
                    MenuEntry(
                        resources.getString(
                            if (recording) {
                                R.string.feature_incall_stop_recording_call
                            } else {
                                R.string.feature_incall_record_call
                            },
                        ),
                    ) { viewModel.toggleRecording(call) },
                )
            }
            if (canHold) {
                add(
                    MenuEntry(
                        resources.getString(
                            if (holding) R.string.feature_incall_resume_call else R.string.feature_incall_hold_call,
                        ),
                    ) { viewModel.toggleHold(call) },
                )
            }
            if (held != null) {
                add(MenuEntry(resources.getString(R.string.feature_incall_swap), onClick = viewModel::swap))
            }
            if (call.isConference) {
                val manage = resources.getString(R.string.feature_incall_manage)
                add(MenuEntry(manage, onClick = { showConference() }))
            }
            contactId?.let { contactId ->
                add(
                    MenuEntry(resources.getString(R.string.feature_incall_view_contact)) {
                        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    },
                )
            }
            if (call.number.isNotEmpty() && !call.isConference) {
                add(
                    MenuEntry(resources.getString(R.string.feature_incall_send_message)) {
                        val uri = Uri.fromParts("smsto", call.number, null)
                        runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, uri)) }
                    },
                )
            }
        }
    }
}

/** The ⋮ button at the top right; its menu is anchored lower, under the caller's name. */
@Composable
private fun CallMenuButton(visible: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(ParloMotion.standard()),
        exit = fadeOut(ParloMotion.standard()),
    ) {
        ParloIconButton(
            icon = Icons.Filled.MoreVert,
            contentDescription = stringResource(R.string.feature_incall_more),
            onClick = {
                haptics.tap()
                onClick()
            },
        )
    }
}

/**
 * One UI's call-screen button: an outlined icon in a subtle circle with a small label. A toggle
 * that is on gets a strong filled circle instead, which fades in.
 */
@Composable
private fun CallButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    checked: Boolean = false,
    enabled: Boolean = true,
    stateDescription: String? = null,
) {
    val haptics = rememberHaptics()
    val toggle = stateDescription != null
    RoundAction(
        icon = icon,
        label = label,
        // A toggle answers with an on or off tick, so the hand feels which way it went.
        onClick = {
            if (toggle) haptics.toggle(!checked)
            onClick()
        },
        modifier = modifier.width(92.dp),
        checked = checked,
        enabled = enabled,
        size = 56.dp,
        // Every tile is a subtle circle; only a toggle that is on gets the strong fill.
        containerColor = if (checked) null else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
        stateDescription = stateDescription,
        haptic = !toggle,
    )
}

/**
 * The bottom panel, as One UI lays it out: six plain buttons in two rows (Add call or Merge,
 * Record or Hold, Bluetooth; Speaker, Mute, Keypad) and the red end button under them.
 */
@Composable
private fun CallPanel(
    call: OngoingCall,
    state: InCallUiState,
    keypadShown: Boolean,
    onToggleKeypad: () -> Unit,
    onShowAudio: () -> Unit,
    viewModel: InCallViewModel,
) {
    val haptics = rememberHaptics()
    val audio = state.calls.audio
    val on = stringResource(R.string.feature_incall_on)
    val off = stringResource(R.string.feature_incall_off)
    val canHold = CallCapability.Hold in call.capabilities || call.state == CallState.Holding
    val canMerge = state.calls.held?.takeIf { it.id != call.id } != null ||
        CallCapability.MergeConference in call.capabilities
    val holding = call.state == CallState.Holding
    val recording = state.recordingCallId == call.id
    val bluetooth = audio.available.filterIsInstance<AudioRoute.Bluetooth>()
    val onBluetooth = audio.route is AudioRoute.Bluetooth

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(top = 18.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ButtonRow {
            if (canMerge) {
                CallButton(
                    Icons.AutoMirrored.Outlined.CallMerge,
                    stringResource(R.string.feature_incall_merge),
                    viewModel::merge,
                )
            } else {
                CallButton(
                    Icons.Outlined.Add,
                    stringResource(R.string.feature_incall_add_call),
                    onClick = { viewModel.requestAddCall() },
                    enabled = state.calls.canAddCall,
                )
            }
            if (state.canRecord) {
                CallButton(
                    icon = Icons.Outlined.FiberManualRecord,
                    label = stringResource(
                        if (recording) R.string.feature_incall_recording else R.string.feature_incall_record,
                    ),
                    onClick = { viewModel.toggleRecording(call) },
                    checked = recording,
                    stateDescription = if (recording) on else off,
                )
            } else {
                CallButton(
                    icon = if (holding) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                    label = stringResource(
                        if (holding) R.string.feature_incall_resume else R.string.feature_incall_hold,
                    ),
                    onClick = { viewModel.toggleHold(call) },
                    checked = holding,
                    enabled = canHold,
                )
            }
            // One tap moves the sound to the headset and back; with several headsets, it asks which.
            CallButton(
                icon = Icons.Outlined.Bluetooth,
                label = (audio.route as? AudioRoute.Bluetooth)?.name
                    ?: stringResource(R.string.feature_incall_route_bluetooth),
                onClick = {
                    when {
                        onBluetooth -> viewModel.setRoute(AudioRoute.Earpiece)
                        bluetooth.size == 1 -> viewModel.setRoute(bluetooth.first())
                        else -> onShowAudio()
                    }
                },
                checked = onBluetooth,
                enabled = bluetooth.isNotEmpty(),
                stateDescription = if (onBluetooth) on else off,
            )
        }
        ButtonRow {
            CallButton(
                icon = Icons.AutoMirrored.Outlined.VolumeUp,
                label = stringResource(R.string.feature_incall_speaker),
                onClick = viewModel::toggleSpeaker,
                checked = audio.route == AudioRoute.Speaker,
                stateDescription = if (audio.route == AudioRoute.Speaker) on else off,
            )
            CallButton(
                icon = if (audio.muted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                label = stringResource(R.string.feature_incall_mute),
                onClick = { viewModel.toggleMute(audio.muted) },
                checked = audio.muted,
                enabled = CallCapability.Mute in call.capabilities || audio.muted,
                stateDescription = if (audio.muted) on else off,
            )
            CallButton(
                icon = Icons.Outlined.Dialpad,
                label = stringResource(
                    if (keypadShown) R.string.feature_incall_hide_keypad else R.string.feature_incall_keypad,
                ),
                onClick = onToggleKeypad,
                checked = keypadShown,
            )
        }
        Spacer(Modifier.height(6.dp))
        RoundAction(
            icon = Icons.Filled.CallEnd,
            label = stringResource(R.string.feature_incall_hang_up),
            onClick = {
                haptics.reject()
                viewModel.hangUp(call)
            },
            containerColor = ParloRed,
            contentColor = Color.White,
            size = 64.dp,
            showLabel = false,
            haptic = false,
        )
    }
}

@Composable
private fun ButtonRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.widthIn(max = 340.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Top,
        content = content,
    )
}

@Composable
private fun HeldBanner(held: OngoingCall, state: InCallUiState, onSwap: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.feature_incall_on_hold_banner),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(callTitle(held, state.caller(held)), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            }
            ParloButton(
                text = stringResource(R.string.feature_incall_swap),
                onClick = onSwap,
                style = ButtonStyle.Text,
            )
        }
    }
}

@Composable
private fun CallWaitingCard(waiting: OngoingCall, state: InCallUiState, viewModel: InCallViewModel) {
    val caller = state.caller(waiting)
    Surface(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(name = caller.name, photoUri = caller.photoUri)
                Column {
                    Text(
                        stringResource(R.string.feature_incall_waiting_title),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(callTitle(waiting, caller), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
            }
            ParloButton(
                text = stringResource(R.string.feature_incall_hold_and_answer),
                onClick = { viewModel.answer(waiting) },
                modifier = Modifier.fillMaxWidth(),
            )
            ParloButton(
                text = stringResource(R.string.feature_incall_end_and_answer),
                onClick = { viewModel.endAndAnswer(waiting) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Tonal,
            )
            ParloButton(
                text = stringResource(R.string.feature_incall_decline),
                onClick = { viewModel.decline(waiting) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Text,
                contentColor = ParloRed,
            )
        }
    }
}

/**
 * The screen for the moment after a call: laid out like the live one so the avatar and name stay
 * where they were, with how long it lasted and one-tap Call back and Message.
 */
@Composable
private fun EndedCall(call: OngoingCall, state: InCallUiState, viewModel: InCallViewModel) {
    val ended = call.copy(state = CallState.Disconnected)
    val context = LocalContext.current
    val caller = state.caller(call)
    // The call is gone from Telecom, so the length is fixed when this screen first appears.
    val duration = remember {
        call.connectedAtMillis?.let { formatElapsed(((System.currentTimeMillis() - it) / 1_000).coerceAtLeast(0)) }
    }
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    val canReach = call.number.isNotEmpty() && !call.isConference && !call.isEmergency
    // Laid out exactly like ActiveCall: same header row, title, avatar area and bottom panel, so
    // nothing moves when the call ends; only the status text changes.
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(48.dp), contentAlignment = Alignment.Center) {
            CallStatusLine(ended)
        }
        Spacer(Modifier.height(24.dp))
        CallTitle(ended, state)
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!call.isConference) Avatar(name = caller.name, photoUri = caller.photoUri, size = 112.dp)
            Box(Modifier.height(DURATION_SLOT), contentAlignment = Alignment.Center) {
                if (duration != null) {
                    Text(
                        stringResource(R.string.feature_incall_duration, duration),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // The live panel, invisible and untouchable, keeps the height the buttons had; the
        // actions fade in where it was.
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .graphicsLayer { alpha = 0f }
                    .clearAndSetSemantics {}
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                    },
            ) {
                CallPanel(ended, state, keypadShown = false, onToggleKeypad = {}, onShowAudio = {}, viewModel)
            }
            androidx.compose.animation.AnimatedVisibility(
                visibleState = shown,
                enter = fadeIn(ParloMotion.standard()) + slideInVertically(ParloMotion.gentle()) { it / 4 },
                exit = fadeOut(ParloMotion.standard()),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    if (canReach) {
                        RoundAction(
                            icon = Icons.Filled.Call,
                            label = stringResource(R.string.feature_incall_call_back),
                            onClick = { viewModel.callBack(call) },
                            size = 64.dp,
                        )
                        RoundAction(
                            icon = Icons.AutoMirrored.Outlined.Message,
                            label = stringResource(R.string.feature_incall_message),
                            onClick = { ExternalActions.message(context, call.number) },
                            size = 64.dp,
                        )
                    }
                }
            }
        }
    }
}
