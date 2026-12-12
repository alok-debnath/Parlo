package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.outlined.Voicemail
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRed
import io.github.alokdebnath.parlo.core.model.CallCapability
import io.github.alokdebnath.parlo.core.model.OngoingCall
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The ringing screen: who is calling, a pulsing avatar, and the answer slider. */
@Composable
internal fun IncomingCall(call: OngoingCall, state: InCallUiState, viewModel: InCallViewModel) {
    var showMessages by rememberSaveable { mutableStateOf(false) }
    val caller = state.caller(call)
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entrance.animateTo(1f, ParloMotion.gentle()) }

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.graphicsLayer {
                alpha = entrance.value
                translationY = (1f - entrance.value) * 40.dp.toPx()
            },
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CallStatusLine(call, callStatus(call), sideClearance = 24.dp)
            }
            Spacer(Modifier.height(24.dp))
            CallTitle(call, state)
        }
        Spacer(Modifier.weight(1f))
        PulsingAvatar(name = caller.name, photoUri = caller.photoUri)
        Spacer(Modifier.weight(1f))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                alpha = entrance.value
                translationY = (1f - entrance.value) * 80.dp.toPx()
            },
        ) {
            val canMessage = CallCapability.RespondViaText in call.capabilities
            if (canMessage || state.canAssist) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    if (canMessage) {
                        SecondaryAction(
                            icon = Icons.AutoMirrored.Outlined.Message,
                            label = stringResource(R.string.feature_incall_decline_with_message),
                            onClick = { showMessages = true },
                        )
                    }
                    if (state.canAssist) {
                        SecondaryAction(
                            icon = Icons.Outlined.Voicemail,
                            label = stringResource(R.string.feature_incall_send_to_assistant),
                            onClick = { viewModel.sendToAssistant(call) },
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            AnswerSlider(onAnswer = { viewModel.answer(call) }, onDecline = { viewModel.decline(call) })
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

/** The caller's avatar with soft rings spreading out from it while the phone rings. */
@Composable
private fun PulsingAvatar(name: String?, photoUri: String?) {
    // A slow, barely there breath: alive, not attention-seeking.
    val breath by rememberInfiniteTransition(label = "breath").animateFloat(
        initialValue = 1f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS / 2, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath",
    )
    Avatar(
        name = name,
        photoUri = photoUri,
        size = 104.dp,
        modifier = Modifier.graphicsLayer {
            scaleX = breath
            scaleY = breath
        },
    )
}

/**
 * One UI's answer control: a green phone on the left and a red one on the right. Drag either
 * one outwards past the ring that grows around it to answer or decline; let go sooner and it
 * springs home. TalkBack users get plain Answer and Decline actions.
 */
@Composable
private fun AnswerSlider(onAnswer: () -> Unit, onDecline: () -> Unit) {
    // One decision per call: once either circle fires, both stop listening.
    var done by remember { mutableStateOf(false) }
    // If Telecom doesn't act on the choice, give the circles back after a moment.
    LaunchedEffect(done) {
        if (done) {
            delay(RETRY_AFTER_MILLIS)
            done = false
        }
    }
    val haptics = rememberHaptics()
    fun decide(action: () -> Unit) {
        if (!done) {
            done = true
            haptics.confirm()
            action()
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 44.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        DragCircle(
            icon = Icons.Filled.Call,
            label = stringResource(R.string.feature_incall_answer),
            color = ParloGreen,
            enabled = !done,
            onAction = { decide(onAnswer) },
        )
        DragCircle(
            icon = Icons.Filled.CallEnd,
            label = stringResource(R.string.feature_incall_decline),
            color = ParloRed,
            enabled = !done,
            onAction = { decide(onDecline) },
        )
    }
}

/** Holds the running spring-home animation, so a new drag can stop it. */
private class SpringBack {
    var job: Job? = null
}

private const val RETRY_AFTER_MILLIS = 4_000L
private val CircleSize = 64.dp
private val DragDistance = 90.dp

@Composable
private fun DragCircle(icon: ImageVector, label: String, color: Color, enabled: Boolean, onAction: () -> Unit) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    // Where the finger has pulled the circle; updated synchronously on every drag event.
    var offset by remember { mutableStateOf(Offset.Zero) }
    val springBack = remember { SpringBack() }
    val action by rememberUpdatedState(onAction)
    val reach = with(LocalDensity.current) { DragDistance.toPx() }
    val progress = (offset.getDistance() / reach).coerceIn(0f, 1f)
    val armed = progress >= 1f
    LaunchedEffect(armed) { if (armed) haptics.threshold() }
    // A gentle nudge while it waits, so it reads as something to drag.
    val nudge by rememberInfiniteTransition(label = "nudge").animateFloat(
        initialValue = 1f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "nudge",
    )
    fun home() {
        springBack.job?.cancel()
        val from = offset
        springBack.job = scope.launch {
            animate(Offset.VectorConverter, from, Offset.Zero, animationSpec = ParloMotion.bouncy()) { value, _ ->
                offset = value
            }
        }
    }
    // Given back after a choice that didn't take: return to rest.
    LaunchedEffect(enabled) { if (enabled && offset != Offset.Zero) home() }
    Box(
        modifier = Modifier
            .size(CircleSize)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                role = Role.Button
                onClick(label) {
                    action()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // The ring the circle has to reach; it fades in as the drag starts.
        Box(
            Modifier
                .requiredSize(CircleSize + DragDistance * 2)
                .graphicsLayer {
                    alpha = if (progress > 0f) 0.2f + 0.5f * progress else 0f
                    val s = 0.6f + 0.4f * progress
                    scaleX = s
                    scaleY = s
                }
                .border(1.5.dp, color.copy(alpha = 0.6f), CircleShape)
                .background(color.copy(alpha = 0.06f), CircleShape),
        )
        Box(
            Modifier
                .offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
                .graphicsLayer {
                    val s = if (progress == 0f) nudge else 1f + 0.06f * progress
                    scaleX = s
                    scaleY = s
                }
                .size(CircleSize)
                .background(color, CircleShape)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = {
                            springBack.job?.cancel()
                            haptics.tap()
                        },
                        onDragEnd = { if (offset.getDistance() >= reach) action() else home() },
                        onDragCancel = { home() },
                    ) { change, drag ->
                        change.consume()
                        // Follow the finger, stopping a little past the ring.
                        val next = offset + drag
                        val max = reach * 1.1f
                        val d = next.getDistance()
                        offset = if (d > max) next * (max / d) else next
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun SecondaryAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .widthIn(min = 96.dp)
            .pressable(onClick = onClick, pressedScale = 0.94f, ripple = false)
            .padding(vertical = 8.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val PULSE_MILLIS = 2400
