package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRed
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.recording.ActiveAssistance
import io.github.alokdebnath.parlo.core.recording.AssistancePhase
import kotlin.math.PI
import kotlin.math.sin

/**
 * The call screen while the assistant has the call: what it's doing, a live "listening" wave,
 * and two clear choices: take the call yourself, or end it.
 */
@Composable
internal fun AssistantCall(
    call: OngoingCall,
    assistance: ActiveAssistance,
    state: InCallUiState,
    viewModel: CallActions,
) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CallerHeader(
            call,
            state,
            stringResource(assistance.phase.label()),
            Modifier.padding(top = 32.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.weight(1f))
        ListeningWave(active = assistance.phase == AssistancePhase.Recording)
        AnimatedContent(
            targetState = assistance.listening,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "assistant hint",
            modifier = Modifier.fillMaxWidth(),
        ) { listening ->
            Text(
                text = stringResource(
                    if (listening) {
                        R.string.feature_incall_assistant_hint_listening
                    } else {
                        R.string.feature_incall_assistant_hint
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 16.dp),
            )
        }
        ListenToggle(
            listening = assistance.listening,
            enabled = assistance.phase != AssistancePhase.Saving,
            onChange = { viewModel.setListening(call, it) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        )
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PillButton(
                label = stringResource(R.string.feature_incall_end),
                icon = { Icon(ParloIcons.PhoneDisconnectFill, contentDescription = null, tint = Color.White) },
                color = ParloRed,
                onClick = { viewModel.hangUp(call) },
                modifier = Modifier.weight(1f),
            )
            PillButton(
                label = stringResource(R.string.feature_incall_take_call),
                icon = { Icon(ParloIcons.PhoneFill, contentDescription = null, tint = Color.White) },
                color = ParloGreen,
                onClick = { viewModel.takeOver(call) },
                modifier = Modifier.weight(1.4f),
                enabled = assistance.phase != AssistancePhase.Saving,
            )
        }
    }
}

/** "Listen in": hear the caller live. Off (the default) keeps the phone silent for a meeting. */
@Composable
private fun ListenToggle(
    listening: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val on = stringResource(R.string.feature_incall_listen_on)
    val off = stringResource(R.string.feature_incall_listen_off)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Card))
            .toggleable(value = listening, enabled = enabled, role = Role.Switch) {
                haptics.toggle(it)
                onChange(it)
            }
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .animateContentSize(ParloMotion.standard()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ParloIcons.SpeakerHigh, contentDescription = null, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.feature_incall_listen), style = MaterialTheme.typography.titleMedium)
            Text(
                if (listening) on else off,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = listening, onCheckedChange = null, enabled = enabled)
    }
}

/** Soft sine waves that move while the caller is being recorded and lie flat otherwise. */
@Composable
private fun ListeningWave(active: Boolean) {
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    val color = MaterialTheme.colorScheme.onSurface
    AnimatedContent(targetState = active, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "wave") { on ->
        Canvas(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 32.dp)) {
            val mid = size.height / 2
            repeat(3) { layer ->
                val amplitude = if (on) size.height * (0.32f - layer * 0.08f) else 2f
                val steps = 64
                var last = Offset(0f, mid)
                for (i in 1..steps) {
                    val x = size.width * i / steps
                    val envelope = sin(PI * i / steps).toFloat()
                    val y = mid + amplitude * envelope * sin(i / 6f + phase + layer).toFloat()
                    val next = Offset(x, y)
                    drawLine(color.copy(alpha = 0.55f - layer * 0.15f), last, next, 2.5f, StrokeCap.Round)
                    last = next
                }
            }
        }
    }
}

@Composable
private fun PillButton(
    label: String,
    icon: @Composable () -> Unit,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .height(60.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(if (enabled) color else color.copy(alpha = 0.4f))
            .pressable(onClick = onClick, enabled = enabled, pressedScale = 0.95f),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { icon() }
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

private fun AssistancePhase.label(): Int = when (this) {
    AssistancePhase.Answering -> R.string.feature_incall_assistant_answering
    AssistancePhase.Greeting -> R.string.feature_incall_assistant_greeting
    AssistancePhase.Recording -> R.string.feature_incall_assistant_recording
    AssistancePhase.Saving -> R.string.feature_incall_assistant_saving
}
