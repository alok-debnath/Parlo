package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.RoundAction
import io.github.alokdebnath.parlo.core.designsystem.format.formatElapsed
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.telecom.ExternalActions

/**
 * The screen for the moment after a call: laid out like the live one so the avatar and name stay
 * where they were, with how long it lasted and one-tap Call back and Message.
 */
@Composable
internal fun EndedCall(call: OngoingCall, state: InCallUiState, viewModel: InCallViewModel, poster: Boolean) {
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
        if (poster) {
            PosterHeader(ended, state, recordingSince = null)
        } else {
            Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(48.dp), contentAlignment = Alignment.Center) {
                CallStatusLine(ended)
            }
            Spacer(Modifier.height(24.dp))
            CallTitle(ended, state)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!call.isConference && !poster) Avatar(name = caller.name, photoUri = caller.photoUri, size = 112.dp)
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
                CallPanel(
                    call = ended,
                    state = state,
                    keypadShown = false,
                    onToggleKeypad = {},
                    onShowAudio = {},
                    viewModel = viewModel,
                    glass = poster,
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visibleState = shown,
                enter = fadeIn(ParloMotion.standard()) + slideInVertically(ParloMotion.gentle()) { it / 4 },
                exit = fadeOut(ParloMotion.standard()),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    if (canReach) {
                        RoundAction(
                            icon = ParloIcons.PhoneFill,
                            label = stringResource(R.string.feature_incall_call_back),
                            onClick = { viewModel.callBack(call) },
                            size = 64.dp,
                            containerColor = if (poster) posterGlassFill() else null,
                            circleModifier = if (poster) Modifier.posterGlass() else Modifier,
                        )
                        RoundAction(
                            icon = ParloIcons.ChatCircleDots,
                            label = stringResource(R.string.feature_incall_message),
                            onClick = { ExternalActions.message(context, call.number) },
                            size = 64.dp,
                            containerColor = if (poster) posterGlassFill() else null,
                            circleModifier = if (poster) Modifier.posterGlass() else Modifier,
                        )
                    }
                }
            }
        }
    }
}
