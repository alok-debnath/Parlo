package io.github.alokdebnath.parlo.feature.incall

import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.rememberHazeState
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ParloMenu
import io.github.alokdebnath.parlo.core.designsystem.component.animateFrost
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.CallStyle
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.recording.ActiveAssistance
import io.github.alokdebnath.parlo.core.recording.RecordingProblem
import kotlinx.coroutines.delay

private const val ENDED_SCREEN_MILLIS = 1_500L
private const val TYPED_ENDED_SCREEN_MILLIS = 6_000L

/** Room under the avatar, kept on the live screen too so the avatar doesn't move when the call ends. */
internal val DURATION_SLOT = 40.dp
private const val RECORDING_NOTICE_MILLIS = 4_000L
private const val MUTED_CHECK_MILLIS = 1_000L
private const val MUTED_CHECKS = 2

@Composable
internal fun InCallScreen(onFinished: () -> Unit, viewModel: InCallViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CallScreenHost(state, viewModel, onFinished)
}

/** The call screens for [state], drawn the same whether the calls are real or a preview's. */
@Composable
internal fun CallScreenHost(state: InCallUiState, viewModel: CallActions, onFinished: () -> Unit) {
    val baseScheme = MaterialTheme.colorScheme
    val scheme = remember(baseScheme) { callColorScheme(baseScheme) }
    MaterialTheme(colorScheme = scheme) {
        val screen = state.screen()
        val poster = state.settings.callStyle == CallStyle.Poster && screen !is CallScreen.Assistant
        // The poster follows the call on show; the ended screen keeps the last call.
        val subject = when (screen) {
            is CallScreen.Incoming -> screen.call
            is CallScreen.Active -> screen.call
            is CallScreen.Ended -> screen.call
            is CallScreen.Assistant -> screen.call
        }
        val hazeState = rememberHazeState()
        val frost = if (CanBlur) animateFrost() else 0f
        // What the text over the photo needs to stay readable, from the photo itself.
        val posterCaller = subject?.let(state::caller)
        // Read off the photo by the poster once it has loaded; a new photo starts unread.
        var sampled by remember(posterCaller?.photoUri, posterCaller?.photoVersion) {
            mutableStateOf<PosterLight?>(null)
        }
        val ink = rememberPosterInk(posterLight(posterCaller, sampled), ending = screen is CallScreen.Ended)
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(
                LocalCallFrost provides frost,
                LocalPosterInk provides ink,
                LocalCallScheme provides scheme,
            ) {
                Crossfade(poster, animationSpec = ParloMotion.standard(), label = "backdrop") { showPoster ->
                    if (showPoster) {
                        PosterBackdrop(
                            callId = subject?.id,
                            caller = posterCaller,
                            ending = screen is CallScreen.Ended,
                            hazeState = hazeState,
                            onSampled = { sampled = it },
                        )
                    } else {
                        AuroraBackdrop()
                    }
                }
                CompositionLocalProvider(LocalCallHaze provides hazeState.takeIf { poster }) {
                    CallSurface(scheme, state, viewModel, onFinished)
                }
            }
        }
    }
}

@Composable
private fun CallSurface(scheme: ColorScheme, state: InCallUiState, viewModel: CallActions, onFinished: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent,
        contentColor = scheme.onSurface,
    ) {
        CallContent(state, viewModel, onFinished)
    }
}

/**
 * The colours every call screen is drawn with, whatever the app theme: always dark, because the
 * buttons are frosted white over the Aurora [callBackdrop]. [base] keeps the accents (primary,
 * error and so on); the surfaces and text are replaced, keeping the roles of Parlo's [Backdrop]
 * table: the page is the see-through backdrop, overlays are opaque.
 */
internal fun callColorScheme(base: ColorScheme): ColorScheme = base.copy(
    background = Color.Transparent,
    surface = Color(0xFF101318),
    // Opaque, for sheets, menus and notices over the frosted buttons.
    surfaceBright = Color(0xFF23272F),
    // Buttons and fields on those.
    surfaceContainerHighest = Color(0xFF30353F),
    // A dark veil under the buttons keeps their labels readable.
    surfaceContainer = Color.Black.copy(alpha = 0.28f),
    surfaceContainerHigh = Color.White.copy(alpha = 0.16f),
    onSurface = Color.White,
    onSurfaceVariant = Color.White.copy(alpha = 0.8f),
)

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
private fun CallContent(state: InCallUiState, viewModel: CallActions, onFinished: () -> Unit) {
    // The ended screen stays up while a finger is on the screen, and a while after each action.
    var touching by remember { mutableStateOf(false) }
    var acted by remember { mutableIntStateOf(0) }
    // The screen on show before this composition: a screen's content reads it once, as it enters.
    val shown = remember { arrayOfNulls<CallScreen>(1) }
    val current = state.screen()
    SideEffect { shown[0] = current }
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
            val poster = state.settings.callStyle == CallStyle.Poster &&
                initialState !is CallScreen.Assistant &&
                targetState !is CallScreen.Assistant
            if (poster || (initialState is CallScreen.Active && targetState is CallScreen.Ended)) {
                // The ended screen shares the call's layout: a plain cross-fade keeps the caller's
                // name and picture still instead of doubling them at two scales. The Poster design
                // does the same everywhere: the photo behind never scales with the controls.
                fadeIn(ParloMotion.gentle()) togetherWith fadeOut(ParloMotion.standard())
            } else {
                (fadeIn(ParloMotion.gentle()) + scaleIn(ParloMotion.gentle(), initialScale = 0.96f)) togetherWith
                    (fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 1.02f))
            }
        },
        label = "call screen",
    ) { screen ->
        val poster = state.settings.callStyle == CallStyle.Poster
        // Controls rise in only when the screen is new, not when one poster screen replaces another.
        val riseIn = remember { shown[0].let { it == null || it is CallScreen.Assistant || it is CallScreen.Ended } }
        CompositionLocalProvider(LocalRiseIn provides riseIn) {
            when (screen) {
                is CallScreen.Assistant -> AssistantCall(screen.call, screen.assistance, state, viewModel)

                is CallScreen.Incoming -> when (state.settings.callStyle) {
                    CallStyle.OneUi -> IncomingCall(screen.call, state, viewModel)
                    CallStyle.Classic -> ClassicIncomingCall(screen.call, state, viewModel)
                    CallStyle.Poster -> PosterIncomingCall(screen.call, state, viewModel)
                }

                is CallScreen.Active -> ActiveCall(screen.call, screen.waiting, state, viewModel, poster)

                is CallScreen.Ended -> screen.call?.let {
                    EndedCall(it, state, viewModel, poster, onActed = { acted++ })
                }
            }
        }
    }
    // Close shortly after the last call ends; a new call arriving meanwhile cancels this, and a
    // touch or an action on the screen ([acted]) starts the wait again.
    val endedScreen = state.screen() as? CallScreen.Ended
    val ended = endedScreen != null
    // What was typed on the keypad is offered on the ended screen: give time to act on it.
    val typedShown = endedScreen?.call?.let(state::typed).orEmpty().isNotEmpty()
    // With TalkBack or a longer "time to take action" setting, longer still.
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(ended, touching, state.dialing, typedShown, acted) {
        if (ended && !touching && !state.dialing) {
            val millis = if (typedShown) TYPED_ENDED_SCREEN_MILLIS else ENDED_SCREEN_MILLIS
            delay(
                accessibility?.calculateRecommendedTimeoutMillis(
                    millis,
                    containsIcons = true,
                    containsText = true,
                    containsControls = typedShown || endedScreen?.call?.number?.isNotEmpty() == true,
                ) ?: millis,
            )
            // Whatever was typed was there to act on now; it goes with the screen.
            viewModel.clearTyped()
            onFinished()
        }
    }
}

@Composable
private fun ActiveCall(
    call: OngoingCall,
    waiting: OngoingCall?,
    state: InCallUiState,
    viewModel: CallActions,
    poster: Boolean,
) {
    var showKeypad by rememberSaveable { mutableStateOf(false) }
    var showAudio by rememberSaveable { mutableStateOf(false) }
    var showConference by rememberSaveable { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showNote by rememberSaveable { mutableStateOf(false) }
    val audio = state.calls.audio
    val held = state.calls.held?.takeIf { it.id != call.id }
    val caller = state.caller(call)
    val recordingSince = state.recordingStartedAt.takeIf { state.recordingCallId == call.id }
    // Kept in the view model, by call: hiding the keypad or ending the call doesn't lose it.
    val typed = state.typed(call)

    // The keypad morph: one spring that the header, the controls and the keys all follow.
    val keypadState = animateFloatAsState(if (showKeypad) 1f else 0f, ParloMotion.standard(), label = "keypad")
    val keypad = remember(keypadState) { { keypadState.value } }
    // The keys (and the blur behind them) are only there while any of them can be seen.
    val keysOnScreen by remember { derivedStateOf { keypadState.value > 0.001f } }
    // The note panel takes the stage the same way, on its own spring.
    val noteState = animateFloatAsState(if (showNote) 1f else 0f, ParloMotion.standard(), label = "note")
    val note = remember(noteState) { { noteState.value } }
    // Either one covers the controls: the veil behind and the smaller name follow whichever is up.
    val stageCovered = remember(keypadState, noteState) { { maxOf(keypadState.value, noteState.value) } }
    val coverOnScreen by remember { derivedStateOf { stageCovered() > 0.001f } }
    // While it is up the header's text sits on a blurred, dimmed photo.
    val headerCovered by remember { derivedStateOf { stageCovered() > 0.05f } }
    // Back puts the note or the keypad away before it leaves the call screen.
    BackHandler(enabled = showKeypad || showNote) {
        if (showNote) showNote = false else showKeypad = false
    }
    // The height of the controls' second row, which the keys rise above.
    var stayingRowHeight by remember { mutableIntStateOf(0) }
    // A second call ringing in needs its Answer and Decline, which the keys would cover. If it is
    // declined, the keypad comes back for the same call.
    var reopenKeypadFor by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(waiting?.id) {
        if (waiting != null) {
            if (showKeypad) reopenKeypadFor = call.id
            showKeypad = false
            // The note is kept as typed; the chip under the name brings it back.
            showNote = false
        } else {
            if (reopenKeypadFor == call.id) showKeypad = true
            reopenKeypadFor = null
        }
    }
    // Tones go only to an active call; on hold or still dialling, the keys rest.
    val canSendTones = call.state == CallState.Active

    Box(Modifier.fillMaxSize()) {
        if (coverOnScreen) KeypadVeil(stageCovered, poster)
        // The keyboard of the note lifts the end button with it, so it is never covered.
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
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
            val menuEntries = callMenuEntries(
                call,
                held,
                state,
                onShowConference = { showConference = true },
                onShowNote = { showNote = true },
                viewModel,
            )
            // The header: status row, then name and number, then the tones typed on the keypad.
            // The ⋮ button sits at its top end, and its menu opens over the button, as every menu
            // in the app does.
            Box(Modifier.fillMaxWidth()) {
                if (poster) {
                    PosterHeader(
                        call,
                        state,
                        recordingSince,
                        keypad = keypad,
                        digits = typed,
                        keypadShown = showKeypad,
                        compact = stageCovered,
                    )
                } else {
                    Column {
                        Box(
                            Modifier.fillMaxWidth().padding(top = 4.dp).height(48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CallStatusLine(call, recordingSince)
                        }
                        Spacer(Modifier.height(24.dp))
                        CallTitle(call, state, compact = stageCovered)
                        DtmfDigits(typed, keypad, shown = showKeypad)
                    }
                }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp).height(48.dp)) {
                    // On the poster the button is over the photo like the name, and takes its ink.
                    if (poster) {
                        PosterInk(covered = headerCovered) {
                            CallMenuButton(menuEntries.isNotEmpty()) { showMenu = true }
                        }
                    } else {
                        CallMenuButton(menuEntries.isNotEmpty()) { showMenu = true }
                    }
                    ParloMenu(
                        expanded = showMenu,
                        onDismiss = { showMenu = false },
                        entries = menuEntries,
                        // Frosted, blurring the call screen behind it (InCallActivity marks the
                        // screen as what pop-ups blur), tinted with the call scheme's opaque
                        // overlay colour: a stronger card than elsewhere, as the call screen's own
                        // surfaces are see-through.
                        containerColor = MaterialTheme.colorScheme.colorOf(Backdrop.Overlay),
                    )
                }
            }

            NoteChip(
                visible = state.note(call).isNotEmpty() && !showNote && !showKeypad,
                onClick = { showNote = true },
            )

            // The stage: the avatar over the controls, or the keys in their place.
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.fillMaxSize()) {
                    // The slot under the avatar is where the ended screen shows the duration.
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(
                            Modifier.graphicsLayer {
                                val shown = 1f - stageCovered().coerceIn(0f, 1f)
                                alpha = shown
                                val scale = 0.85f + 0.15f * shown
                                scaleX = scale
                                scaleY = scale
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // The poster is the picture; there is no avatar on it.
                            if (!call.isConference && !poster) {
                                Avatar(name = caller.name, photoUri = caller.photoUri, size = 112.dp)
                            }
                            Spacer(Modifier.height(DURATION_SLOT))
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = waiting != null && !showKeypad,
                            enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy(), initialScale = 0.9f),
                            exit =
                                fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.95f),
                        ) {
                            var lastWaiting by remember { mutableStateOf(waiting) }
                            if (waiting != null) lastWaiting = waiting
                            lastWaiting?.let { CallWaitingCard(it, state, viewModel) }
                        }
                    }
                    RecordingNotice(viewModel)
                    MutedAudioNotice(active = call.state == CallState.Active)
                    CallControlGrid(
                        call = call,
                        state = state,
                        onShowKeypad = { showKeypad = true },
                        onShowAudio = { showAudio = true },
                        viewModel = viewModel,
                        poster = poster,
                        // The note panel covers all of it; the keypad leaves the second row, which has Hide.
                        modifier = Modifier.inert(showNote).graphicsLayer { alpha = 1f - note() },
                        keypad = keypad,
                        keypadShown = showKeypad,
                        onHideKeypad = { showKeypad = false },
                        onBottomRowHeight = { stayingRowHeight = it },
                    )
                }
                if (keysOnScreen) {
                    InCallKeypad(
                        modifier = Modifier.padding(
                            bottom = with(LocalDensity.current) {
                                stayingRowHeight.toDp() +
                                    12.dp
                            },
                        ),
                        progress = keypad,
                        onKey = { digit -> viewModel.playDtmf(call, digit) },
                        onKeyUp = viewModel::stopTone,
                        // Holding 0 types +, as when dialling; the 0 already sent can't be unsent.
                        onPlus = { viewModel.typePlus(call) },
                        enabled = showKeypad && canSendTones,
                    )
                }
                CallNotePanel(
                    visible = showNote,
                    note = state.note(call),
                    onNoteChange = { viewModel.setNote(call, it) },
                    onDone = { showNote = false },
                )
            }

            EndCallRow(onEnd = { viewModel.hangUp(call) }, poster = poster)
        }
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
private fun ColumnScope.RecordingNotice(viewModel: CallActions) {
    var notice by remember { mutableStateOf<RecordingProblem?>(null) }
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
    var lastNotice by remember { mutableStateOf<RecordingProblem?>(null) }
    notice?.let { lastNotice = it }
    AnimatedVisibility(
        visible = notice != null,
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 32.dp, vertical = 12.dp),
        enter = fadeIn(ParloMotion.standard()) + expandVertically(ParloMotion.standard()),
        exit = fadeOut(ParloMotion.standard()) + shrinkVertically(ParloMotion.standard()),
    ) {
        NoticeText(lastNotice?.let { stringResource(it.message()) }.orEmpty())
    }
}

/** The quiet chip the notices above the buttons share, legible on any design's background. */
@Composable
private fun NoticeText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.colorOf(Backdrop.Overlay))
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * Tells the user when the call's sound is muted, which only a recorder that died mid-message can
 * leave behind (the call assistant's own silent message has its own screen); the volume keys undo
 * it. Checked once a second while the call is up, and shown once two checks in a row agree, so
 * the moment between a message ending and its sound returning shows nothing.
 */
@Composable
private fun ColumnScope.MutedAudioNotice(active: Boolean) {
    val audio = LocalContext.current.getSystemService(AudioManager::class.java)
    var muted by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        var streak = 0
        while (active) {
            streak = if (audio.isStreamMute(AudioManager.STREAM_VOICE_CALL)) streak + 1 else 0
            muted = streak >= MUTED_CHECKS
            delay(MUTED_CHECK_MILLIS)
        }
        muted = false
    }
    AnimatedVisibility(
        visible = muted,
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 32.dp, vertical = 12.dp),
        enter = fadeIn(ParloMotion.standard()) + expandVertically(ParloMotion.standard()),
        exit = fadeOut(ParloMotion.standard()) + shrinkVertically(ParloMotion.standard()),
    ) {
        NoticeText(stringResource(R.string.feature_incall_audio_muted))
    }
}

/** The words for a recording problem: what happened, and what to try. */
private fun RecordingProblem.message(): Int = when (this) {
    RecordingProblem.RecorderNotRunning -> R.string.feature_incall_recording_problem_not_running
    RecordingProblem.CouldNotStart -> R.string.feature_incall_recording_problem_start
    RecordingProblem.AudioUnavailable -> R.string.feature_incall_recording_problem_audio
    RecordingProblem.CouldNotFinish -> R.string.feature_incall_recording_problem_finish
    RecordingProblem.Silent -> R.string.feature_incall_recording_problem_silent
    RecordingProblem.CouldNotCopy -> R.string.feature_incall_recording_problem_copy
}
