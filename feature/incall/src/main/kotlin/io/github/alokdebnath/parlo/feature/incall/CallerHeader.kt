package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRedOnDark
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.DisconnectReason
import io.github.alokdebnath.parlo.core.model.OngoingCall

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
                Icon(ParloIcons.SimCard, contentDescription = null, modifier = Modifier.size(14.dp))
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
            text = callTitle(call, caller),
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
            Icon(ParloIcons.SimCard, contentDescription = null, tint = muted, modifier = Modifier.size(14.dp))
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
            Icon(ParloIcons.Phone, contentDescription = null, tint = muted, modifier = Modifier.size(14.dp))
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

private const val TIMER_KEY = "timer"

private data class StatusKey(val state: CallState, val reason: DisconnectReason?)

/**
 * "● REC 00:12" on a small dark chip, the dot pulsing gently. The chip is what keeps it readable:
 * red text would vanish on a red photo, so the red is only the dot, on a surface that is the same
 * whatever is behind it, with neutral text beside it.
 */
@Composable
private fun RecordingTimer(sinceMillis: Long, style: androidx.compose.ui.text.TextStyle) {
    val pulse by rememberInfiniteTransition(label = "rec").animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dot",
    )
    val recording = stringResource(R.string.feature_incall_recording)
    // The call's own scheme, not the poster's ink: the chip stays dark under any photo.
    val colors = LocalCallScheme.current ?: MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .padding(start = 10.dp)
            .clip(CircleShape)
            .background(colors.colorOf(Backdrop.Overlay))
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = recording },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(7.dp)
                .graphicsLayer { alpha = pulse }
                .background(ParloRedOnDark, CircleShape),
        )
        Text(
            stringResource(R.string.feature_incall_rec) + " " + rememberElapsed(sinceMillis),
            style = style.copy(shadow = null),
            color = colors.onSurface,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

/**
 * The caller's name, large, and the number with its label under it. [compact] (0 to 1, read while
 * drawing) shrinks both up towards the top, to make room for the in-call keypad.
 */
@Composable
internal fun CallTitle(call: OngoingCall, state: InCallUiState, compact: () -> Float = { 0f }) {
    val caller = state.caller(call)
    val conferenceSize = if (call.isConference) state.calls.childrenOf(call).size else 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shrinkTowardsTop { 1f - (1f - COMPACT_TITLE_SCALE) * compact().coerceIn(0f, 1f) }
            .padding(horizontal = 28.dp)
            .animateContentSize(ParloMotion.standard()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = callTitle(call, caller),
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
                // Too small to read once the name has shrunk, so it fades away first.
                modifier = Modifier.graphicsLayer { alpha = (1f - compact() * 2f).coerceIn(0f, 1f) },
            )
        }
    }
}
