package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Voicemail
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRed
import io.github.alokdebnath.parlo.core.model.CallCapability
import io.github.alokdebnath.parlo.core.model.OngoingCall
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The Classic incoming call, after the old OnePlus dialer: the caller's name large on the left,
 * and one round button at the bottom that is swiped up to answer or down to decline, with
 * chevrons that show the way. Message and voicemail sit small in the bottom corners.
 */
@Composable
internal fun ClassicIncomingCall(call: OngoingCall, state: InCallUiState, viewModel: InCallViewModel) {
    var showMessages by rememberSaveable(call.id) { mutableStateOf(false) }
    val caller = state.caller(call)
    val canMessage = CallCapability.RespondViaText in call.capabilities

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        // The name area takes what's left and scrolls if it must, so the swipe button always fits
        // (large fonts, landscape).
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .animateContentSize(ParloMotion.standard())
                .verticalScroll(rememberScrollState())
                .padding(start = 32.dp, end = 32.dp, top = 48.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // The name arrives after the contact lookup; fade it in over the number.
            Crossfade(callTitle(call, caller), animationSpec = ParloMotion.standard(), label = "name") { title ->
                Text(
                    title,
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 40.sp, lineHeight = 48.sp),
                    fontWeight = FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
            }
            val subtitle = callSubtitle(call, caller)
            val sim = call.account?.label
            val details = when {
                subtitle != null && sim != null -> stringResource(R.string.feature_incall_details_pair, subtitle, sim)
                else -> subtitle ?: sim.orEmpty()
            }
            if (details.isNotEmpty()) {
                Text(
                    details,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                callStatus(call),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp)) {
            if (canMessage) {
                CornerAction(
                    icon = Icons.AutoMirrored.Outlined.Message,
                    label = stringResource(R.string.feature_incall_decline_with_message),
                    onClick = { showMessages = true },
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
            if (state.canAssist) {
                CornerAction(
                    icon = Icons.Outlined.Voicemail,
                    label = stringResource(R.string.feature_incall_send_to_assistant),
                    onClick = { viewModel.sendToAssistant(call) },
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
            SwipeUpDownButton(
                onAnswer = { viewModel.answer(call) },
                onDecline = { viewModel.decline(call) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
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

private val ButtonSize = 72.dp
private val Travel = 120.dp
private const val RETRY_MILLIS = 4_000L

/** How far along the travel counts as a decision; a little short of the end feels natural. */
private const val ARM_FRACTION = 0.8f

/** Holds the running spring-home animation, so a new drag can stop it. */
private class Homing {
    var job: Job? = null
}

/**
 * One white button between two sets of chevrons: green ones above (swipe up to answer), red ones
 * below (swipe down to decline). The button follows the finger and takes the colour of the
 * direction it heads; past the mark it ticks, and letting go there answers or declines.
 */
@Composable
private fun SwipeUpDownButton(onAnswer: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val answer by rememberUpdatedState(onAnswer)
    val decline by rememberUpdatedState(onDecline)
    val reach = with(LocalDensity.current) { Travel.toPx() }
    // Negative is up (answer), positive is down (decline).
    var offset by remember { mutableFloatStateOf(0f) }
    var done by remember { mutableStateOf(false) }
    val homing = remember { Homing() }
    val progress = (offset / reach).coerceIn(-1f, 1f)
    val armed = abs(progress) >= ARM_FRACTION
    LaunchedEffect(armed) { if (armed) haptics.threshold() }
    fun home() {
        homing.job?.cancel()
        val from = offset
        homing.job = scope.launch {
            animate(Float.VectorConverter, from, 0f, animationSpec = ParloMotion.bouncy()) { value, _ ->
                offset = value
            }
        }
    }

    // If Telecom doesn't act on the choice, give the button back, back at rest.
    LaunchedEffect(done) {
        if (done) {
            delay(RETRY_MILLIS)
            done = false
            home()
        }
    }

    fun decide(action: () -> Unit) {
        if (!done) {
            done = true
            haptics.confirm()
            action()
        } else {
            home()
        }
    }

    val answerLabel = stringResource(R.string.feature_incall_answer)
    val declineLabel = stringResource(R.string.feature_incall_decline)
    val hint = stringResource(R.string.feature_incall_swipe_hint)
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = hint
            customActions = listOf(
                CustomAccessibilityAction(answerLabel) {
                    decide(answer)
                    true
                },
                CustomAccessibilityAction(declineLabel) {
                    decide(decline)
                    true
                },
            )
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Chevrons(up = true, color = ParloGreen, fade = 1f - (progress.coerceAtLeast(0f) * 2f).coerceAtMost(1f))
        Spacer(Modifier.height(12.dp))
        val fill = when {
            progress < 0f -> lerp(Color.White, ParloGreen, -progress)
            else -> lerp(Color.White, ParloRed, progress)
        }
        // Green heading up, red heading down, white once the fill is strong enough to carry it.
        val glyph = when {
            progress < -0.5f || progress > 0.5f -> Color.White
            progress > 0f -> ParloRed
            else -> ParloGreen
        }
        Box(
            Modifier
                .offset { IntOffset(0, offset.roundToInt()) }
                .size(ButtonSize)
                .background(fill, CircleShape)
                .pointerInput(done, reach) {
                    if (done) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = {
                            homing.job?.cancel()
                            haptics.tap()
                        },
                        onDragEnd = {
                            when {
                                offset <= -reach * ARM_FRACTION -> decide(answer)
                                offset >= reach * ARM_FRACTION -> decide(decline)
                                else -> home()
                            }
                        },
                        onDragCancel = { home() },
                    ) { change, drag ->
                        change.consume()
                        offset = (offset + drag).coerceIn(-reach * 1.1f, reach * 1.1f)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Call,
                contentDescription = null,
                tint = glyph,
                modifier = Modifier.size(30.dp).graphicsLayer { rotationZ = 135f * progress.coerceAtLeast(0f) },
            )
        }
        Spacer(Modifier.height(12.dp))
        Chevrons(up = false, color = ParloRed, fade = 1f - ((-progress).coerceAtLeast(0f) * 2f).coerceAtMost(1f))
    }
}

/** Three chevrons lighting up one after another in the swipe direction. */
@Composable
private fun Chevrons(up: Boolean, color: Color, fade: Float) {
    val phase by rememberInfiniteTransition(label = "chevrons").animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1_500, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((-10).dp),
        modifier = Modifier.graphicsLayer { alpha = fade },
    ) {
        repeat(3) { i ->
            // Up chevrons light from the bottom one upwards; down ones from the top downwards.
            val step = if (up) 2 - i else i
            Icon(
                if (up) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = color,
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer {
                        val lit = 1f - ((phase - step + 3f) % 3f) / 3f
                        alpha = 0.25f + 0.75f * lit
                    },
            )
        }
    }
}

@Composable
private fun CornerAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(48.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
            .pressable(onClick = onClick, pressedScale = 0.9f, role = Role.Button)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
    }
}
