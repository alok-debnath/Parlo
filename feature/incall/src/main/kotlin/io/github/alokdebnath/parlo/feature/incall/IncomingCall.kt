package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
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
import kotlin.math.abs
import kotlin.math.roundToInt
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
        CallerHeader(
            call,
            state,
            callStatus(call),
            Modifier.padding(top = 32.dp).graphicsLayer {
                alpha = entrance.value
                translationY = (1f - entrance.value) * 40.dp.toPx()
            },
        )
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
                Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    if (canMessage) {
                        SecondaryAction(
                            icon = Icons.AutoMirrored.Filled.Message,
                            label = stringResource(R.string.feature_incall_decline_with_message),
                            onClick = { showMessages = true },
                        )
                    }
                    if (state.canAssist) {
                        SecondaryAction(
                            icon = Icons.Filled.Voicemail,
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
    val transition = rememberInfiniteTransition(label = "pulse")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS, easing = LinearEasing)),
        label = "phase",
    )
    val breath by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS / 2, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath",
    )
    val ring = MaterialTheme.colorScheme.onSurface
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(280.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val base = 66.dp.toPx()
            val reach = size.minDimension / 2 - base
            repeat(RINGS) { i ->
                val t = (phase + i.toFloat() / RINGS) % 1f
                drawCircle(
                    color = ring.copy(alpha = 0.16f * (1f - t)),
                    radius = base + reach * t,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                )
            }
        }
        Avatar(
            name = name,
            photoUri = photoUri,
            size = 132.dp,
            modifier = Modifier.graphicsLayer {
                scaleX = breath
                scaleY = breath
            },
        )
    }
}

/**
 * One slider for both answers: drag the knob right to answer or left to decline. A drag, not a
 * tap, so a phone in a pocket can't pick up or hang up. The knob turns green or red as it goes,
 * ticks when it passes the point of no return, and nudges now and then to show it moves.
 * TalkBack users get plain Answer and Decline actions.
 */
@Composable
private fun AnswerSlider(onAnswer: () -> Unit, onDecline: () -> Unit) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var armed by remember { mutableStateOf(0) }
    var done by remember { mutableStateOf(false) }
    val answerLabel = stringResource(R.string.feature_incall_answer)
    val declineLabel = stringResource(R.string.feature_incall_decline)
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .height(KNOB + 16.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .semantics {
                contentDescription = "$answerLabel / $declineLabel"
                customActions = listOf(
                    CustomAccessibilityAction(answerLabel) {
                        onAnswer()
                        true
                    },
                    CustomAccessibilityAction(declineLabel) {
                        onDecline()
                        true
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val travel = with(density) { (maxWidth - KNOB - 16.dp).toPx() / 2 }
        val threshold = travel * 0.75f
        val progress = (offset.value / travel).coerceIn(-1f, 1f)

        // Idle hint: a small nudge each way every few seconds.
        LaunchedEffect(Unit) {
            while (!done) {
                delay(HINT_PAUSE_MILLIS)
                if (offset.value == 0f && !done) {
                    offset.animateTo(
                        0f,
                        keyframes {
                            durationMillis = 900
                            with(density) { 18.dp.toPx() } at 220
                            0f at 450
                            with(density) { -18.dp.toPx() } at 670
                            0f at 900
                        },
                    )
                }
            }
        }

        // "Decline" at the red end, "Answer" at the green end, fading as the knob heads away.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.graphicsLayer { alpha = 1f - progress.coerceAtLeast(0f) },
            ) {
                Icon(Icons.Filled.CallEnd, contentDescription = null, tint = ParloRed, modifier = Modifier.size(20.dp))
                Text(
                    declineLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.graphicsLayer { alpha = 1f + progress.coerceAtMost(0f) },
            ) {
                Text(
                    answerLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Icon(Icons.Filled.Call, contentDescription = null, tint = ParloGreen, modifier = Modifier.size(20.dp))
            }
        }

        val knobColor = when {
            progress > 0f -> lerp(MaterialTheme.colorScheme.onSurface, ParloGreen, (progress * 1.4f).coerceAtMost(1f))
            progress < 0f -> lerp(MaterialTheme.colorScheme.onSurface, ParloRed, (-progress * 1.4f).coerceAtMost(1f))
            else -> MaterialTheme.colorScheme.onSurface
        }
        Box(
            modifier = Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .size(KNOB)
                .graphicsLayer {
                    val s = 1f + abs(progress) * 0.08f
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(knobColor)
                .draggable(
                    orientation = Orientation.Horizontal,
                    enabled = !done,
                    onDragStarted = { haptics.tap() },
                    state = rememberDraggableState { delta ->
                        scope.launch {
                            val next = (offset.value + delta).coerceIn(-travel, travel)
                            offset.snapTo(next)
                            val side = when {
                                next >= threshold -> 1
                                next <= -threshold -> -1
                                else -> 0
                            }
                            if (side != armed) {
                                armed = side
                                if (side != 0) haptics.threshold()
                            }
                        }
                    },
                    onDragStopped = {
                        when (armed) {
                            1 -> {
                                done = true
                                haptics.confirm()
                                offset.animateTo(travel, ParloMotion.standard())
                                onAnswer()
                            }

                            -1 -> {
                                done = true
                                haptics.reject()
                                offset.animateTo(-travel, ParloMotion.standard())
                                onDecline()
                            }

                            else -> offset.animateTo(0f, ParloMotion.bouncy())
                        }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (progress < 0f) Icons.Filled.CallEnd else Icons.Filled.Call,
                contentDescription = null,
                tint = if (progress == 0f) MaterialTheme.colorScheme.surface else Color.White,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

/** A small round translucent button with a label, for secondary choices on the ringing screen. */
@Composable
private fun SecondaryAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.pressable(onClick = onClick, pressedScale = 0.9f),
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null)
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

private val KNOB = 64.dp
private const val RINGS = 3
private const val PULSE_MILLIS = 2400
private const val HINT_PAUSE_MILLIS = 3500L
