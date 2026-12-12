package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.SwapCalls
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.CallBackgroundBrush
import io.github.alokdebnath.parlo.core.designsystem.component.Dialpad
import io.github.alokdebnath.parlo.core.designsystem.component.RoundAction
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRed
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.CallAudio
import io.github.alokdebnath.parlo.core.model.CallCapability
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.telecom.CallsState
import kotlinx.coroutines.delay

private const val ENDED_SCREEN_MILLIS = 1_500L

@Composable
internal fun InCallScreen(onFinished: () -> Unit, viewModel: InCallViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val calls = state.calls

    val backdrop = state.settings.callBackground
    val onGradient = CallBackgroundBrush.isDark(backdrop)
    val baseScheme = MaterialTheme.colorScheme
    // On a gradient, buttons are frosted white so the colours show through.
    val scheme = if (onGradient) {
        baseScheme.copy(
            background = Color.Transparent,
            surfaceContainer = Color.White.copy(alpha = 0.14f),
            surfaceContainerHigh = Color.White.copy(alpha = 0.20f),
            onSurface = Color.White,
            onSurfaceVariant = Color.White.copy(alpha = 0.78f),
        )
    } else {
        baseScheme
    }
    MaterialTheme(colorScheme = scheme) {
        Surface(
            modifier = Modifier.fillMaxSize().background(CallBackgroundBrush.of(backdrop, baseScheme.background)),
            color = Color.Transparent,
            contentColor = scheme.onSurface,
        ) {
            CallContent(calls, state, viewModel, onFinished)
        }
    }
}

@Composable
private fun CallContent(calls: CallsState, state: InCallUiState, viewModel: InCallViewModel, onFinished: () -> Unit) {
    val incoming = calls.incoming
    val foreground = calls.foreground ?: calls.held
    when {
        incoming != null && foreground == null -> IncomingCall(incoming, state, viewModel)

        foreground != null -> ActiveCall(foreground, incoming, state, viewModel)

        else -> {
            state.lastCall?.let { EndedCall(it, state) }
            LaunchedEffect(Unit) {
                delay(ENDED_SCREEN_MILLIS)
                onFinished()
            }
        }
    }
}

@Composable
private fun CallerHeader(call: OngoingCall, state: InCallUiState, status: String, modifier: Modifier = Modifier) {
    val caller = state.caller(call)
    val conferenceSize = if (call.isConference) state.calls.childrenOf(call).size else 0
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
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
        Text(
            text = if (call.isEmergency) stringResource(R.string.feature_incall_emergency) else status,
            style = if (isTimer) ParloThemeExtras.typography.numberDisplay else MaterialTheme.typography.titleMedium,
            color = if (call.isEmergency) ParloRed else MaterialTheme.colorScheme.onSurfaceVariant,
        )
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

@Composable
private fun IncomingCall(call: OngoingCall, state: InCallUiState, viewModel: InCallViewModel) {
    var showMessages by rememberSaveable { mutableStateOf(false) }
    val caller = state.caller(call)
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CallerHeader(call, state, callStatus(call), Modifier.padding(top = 32.dp))
        Spacer(Modifier.weight(1f))
        Avatar(name = caller.name, photoUri = caller.photoUri, size = 132.dp)
        Spacer(Modifier.weight(1f))
        SwipeToAnswer(onAnswer = { viewModel.answer(call) }, onDecline = { viewModel.decline(call) })
        Text(
            text = stringResource(R.string.feature_incall_swipe_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp),
        )
        if (CallCapability.RespondViaText in call.capabilities) {
            TextButton(onClick = { showMessages = true }, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.feature_incall_decline_with_message))
            }
        }
    }
    if (showMessages) {
        QuickDeclineSheet(
            messages = state.settings.quickDeclineMessages,
            onSend = { message ->
                showMessages = false
                viewModel.decline(call, message)
            },
            onDismiss = { showMessages = false },
        )
    }
}

@Composable
private fun ActiveCall(call: OngoingCall, waiting: OngoingCall?, state: InCallUiState, viewModel: InCallViewModel) {
    var showKeypad by rememberSaveable { mutableStateOf(false) }
    var showAudio by rememberSaveable { mutableStateOf(false) }
    var showConference by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    val audio = state.calls.audio
    val held = state.calls.held?.takeIf { it.id != call.id }
    val caller = state.caller(call)

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        held?.let { HeldBanner(it, state, onSwap = viewModel::swap) }
        CallerHeader(call, state, callStatus(call), Modifier.padding(top = 32.dp))

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AnimatedContent(targetState = showKeypad, label = "keypad") { keypad ->
                if (keypad) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(typed, style = ParloThemeExtras.typography.numberLarge, maxLines = 1)
                        Dialpad(
                            onKey = { digit ->
                                typed += digit
                                viewModel.playDtmf(call, digit)
                            },
                            onKeyUp = { viewModel.stopDtmf(call) },
                            showLetters = false,
                        )
                    }
                } else if (waiting == null) {
                    Avatar(name = caller.name, photoUri = caller.photoUri, size = 132.dp)
                }
            }
            waiting?.let { if (!showKeypad) CallWaitingCard(it, state, viewModel) }
        }

        ControlsPanel(
            call = call,
            held = held,
            state = state,
            keypadShown = showKeypad,
            onToggleKeypad = { showKeypad = !showKeypad },
            onShowAudio = { showAudio = true },
            onShowConference = { showConference = true },
            viewModel = viewModel,
        )
    }

    if (showAudio) AudioRouteSheet(audio, onSelect = viewModel::setRoute, onDismiss = { showAudio = false })
    if (showConference && call.isConference) {
        ConferenceSheet(
            children = state.calls.childrenOf(call),
            callerOf = state::caller,
            onSeparate = viewModel::separate,
            onRemove = viewModel::hangUp,
            onDismiss = { showConference = false },
        )
    }
    if (call.state == CallState.SelectingAccount && state.accounts.isNotEmpty()) {
        AccountSheet(
            accounts = state.accounts,
            onSelect = { account, remember -> viewModel.selectAccount(call, account, remember) },
            onDismiss = { viewModel.hangUp(call) },
        )
    }
    call.postDialWait?.let { digits -> PostDialDialog(digits) { viewModel.continuePostDial(call, it) } }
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
            TextButton(onClick = onSwap) { Text(stringResource(R.string.feature_incall_swap)) }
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
            Button(onClick = { viewModel.answer(waiting) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.feature_incall_hold_and_answer))
            }
            OutlinedButton(onClick = { viewModel.endAndAnswer(waiting) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.feature_incall_end_and_answer))
            }
            TextButton(
                onClick = { viewModel.decline(waiting) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = ParloRed),
            ) {
                Text(stringResource(R.string.feature_incall_decline))
            }
        }
    }
}

@Composable
private fun ControlsPanel(
    call: OngoingCall,
    held: OngoingCall?,
    state: InCallUiState,
    keypadShown: Boolean,
    onToggleKeypad: () -> Unit,
    onShowAudio: () -> Unit,
    onShowConference: () -> Unit,
    viewModel: InCallViewModel,
) {
    val audio = state.calls.audio
    val on = stringResource(R.string.feature_incall_on)
    val off = stringResource(R.string.feature_incall_off)
    val canHold = CallCapability.Hold in call.capabilities || call.state == CallState.Holding
    val canMerge = held != null || CallCapability.MergeConference in call.capabilities

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge.copy(
            bottomStart = androidx.compose.foundation.shape.CornerSize(0.dp),
            bottomEnd = androidx.compose.foundation.shape.CornerSize(0.dp),
        ),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.navigationBarsPadding().padding(top = 28.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            ControlRow {
                val recording = state.recordingCallId == call.id
                if (state.canRecord) {
                    RoundAction(
                        icon = Icons.Filled.FiberManualRecord,
                        label = stringResource(
                            if (recording) R.string.feature_incall_recording else R.string.feature_incall_record,
                        ),
                        onClick = { viewModel.toggleRecording(call) },
                        checked = recording,
                        contentColor = if (recording) ParloRed else null,
                        stateDescription = if (recording) on else off,
                    )
                }
                when {
                    canMerge -> RoundAction(
                        Icons.AutoMirrored.Filled.CallMerge,
                        stringResource(R.string.feature_incall_merge),
                        viewModel::merge,
                    )

                    else -> RoundAction(
                        Icons.Filled.AddIcCall,
                        stringResource(R.string.feature_incall_add_call),
                        onClick = { viewModel.requestAddCall() },
                        enabled = state.calls.canAddCall,
                    )
                }
                when {
                    held != null -> RoundAction(
                        Icons.Filled.SwapCalls,
                        stringResource(R.string.feature_incall_swap),
                        viewModel::swap,
                    )

                    call.isConference -> RoundAction(
                        Icons.Filled.Groups,
                        stringResource(R.string.feature_incall_manage),
                        onShowConference,
                    )

                    else -> RoundAction(
                        icon = if (call.state == CallState.Holding) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        label = stringResource(
                            if (call.state ==
                                CallState.Holding
                            ) {
                                R.string.feature_incall_resume
                            } else {
                                R.string.feature_incall_hold
                            },
                        ),
                        onClick = { viewModel.toggleHold(call) },
                        checked = call.state == CallState.Holding,
                        enabled = canHold,
                    )
                }
            }
            ControlRow {
                // With Bluetooth around there are more than two places for the sound, so the
                // button opens the audio picker, as on iOS.
                if (audio.hasBluetooth) {
                    RoundAction(
                        icon = if (audio.route is AudioRoute.Bluetooth) {
                            Icons.Filled.Bluetooth
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        label = audio.bluetoothLabel() ?: stringResource(R.string.feature_incall_audio),
                        onClick = onShowAudio,
                        checked = audio.route != AudioRoute.Earpiece,
                    )
                } else {
                    RoundAction(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        label = stringResource(R.string.feature_incall_speaker),
                        onClick = viewModel::toggleSpeaker,
                        checked = audio.route == AudioRoute.Speaker,
                        stateDescription = if (audio.route == AudioRoute.Speaker) on else off,
                    )
                }
                RoundAction(
                    icon = if (audio.muted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    label = stringResource(R.string.feature_incall_mute),
                    onClick = { viewModel.toggleMute(audio.muted) },
                    checked = audio.muted,
                    enabled = CallCapability.Mute in call.capabilities || audio.muted,
                    stateDescription = if (audio.muted) on else off,
                )
                RoundAction(
                    icon = Icons.Filled.Dialpad,
                    label = stringResource(
                        if (keypadShown) R.string.feature_incall_hide_keypad else R.string.feature_incall_keypad,
                    ),
                    onClick = onToggleKeypad,
                    checked = keypadShown,
                )
            }
            Spacer(Modifier.height(4.dp))
            RoundAction(
                icon = Icons.Filled.CallEnd,
                label = stringResource(R.string.feature_incall_hang_up),
                onClick = { viewModel.hangUp(call) },
                containerColor = ParloRed,
                contentColor = Color.White,
                size = 76.dp,
                showLabel = false,
            )
        }
    }
}

/** The connected Bluetooth device's name, shortened, for the Bluetooth button's label. */
private fun CallAudio.bluetoothLabel(): String? = (route as? AudioRoute.Bluetooth)?.name?.take(14)

@Composable
private fun ControlRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) { content() }
}

@Composable
private fun EndedCall(call: OngoingCall, state: InCallUiState) {
    val caller = state.caller(call)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Column(Modifier.fillMaxWidth().padding(top = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CallerHeader(
                call.copy(state = CallState.Disconnected),
                state,
                callStatus(call.copy(state = CallState.Disconnected)),
            )
            Spacer(Modifier.height(48.dp))
            Avatar(name = caller.name, photoUri = caller.photoUri, size = 132.dp)
        }
    }
}
