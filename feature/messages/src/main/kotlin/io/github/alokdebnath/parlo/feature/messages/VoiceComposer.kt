package io.github.alokdebnath.parlo.feature.messages

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.format.formatElapsed
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import kotlinx.coroutines.delay

/**
 * Voice recording in the composer: tap the mic to start, then Delete (the bin) or the round send
 * button to finish. Asks for the microphone the first time, and stops by itself at
 * [VoiceRecorder.MAX_MILLIS]. A recording is thrown away if the screen is left meanwhile.
 */
@Stable
internal class VoiceState(
    private val recorder: VoiceRecorder,
    private val onRecorded: (Uri) -> Unit,
    private val onFailure: (String) -> Unit,
    private val failedText: String,
) {
    init {
        // The recorder stops itself at the limit; end the message then, keeping what was said.
        recorder.onLimitReached = ::finish
    }

    var recording by mutableStateOf(false)
        private set

    /** The last few loudness readings, newest last, for the meter. */
    var levels by mutableStateOf(List(METER_BARS) { 0f })
        private set
    var elapsedMillis by mutableLongStateOf(0L)
        private set

    fun begin() {
        if (!recorder.start()) {
            onFailure(failedText)
            return
        }
        levels = List(METER_BARS) { 0f }
        elapsedMillis = 0
        recording = true
    }

    /** Called on a timer while recording: moves the meter and ends the message at the limit. */
    fun tick() {
        if (!recording) return
        elapsedMillis = recorder.elapsedMillis
        levels = levels.drop(1) + recorder.level
        if (elapsedMillis >= VoiceRecorder.MAX_MILLIS) finish()
    }

    fun finish() {
        if (!recording) return
        recording = false
        recorder.finish()?.let(onRecorded)
    }

    fun cancel() {
        recording = false
        recorder.cancel()
    }

    companion object {
        const val METER_BARS = 28
        const val TICK_MILLIS = 70L
    }
}

/** Remembers the recording state and the microphone permission request that starts it. */
@Composable
internal fun rememberVoiceState(onRecorded: (Uri) -> Unit): VoiceState {
    val context = LocalContext.current
    val messenger = rememberMessenger()
    val recorded by rememberUpdatedState(onRecorded)
    val failed = stringResource(R.string.feature_messages_voice_failed)
    val state = remember {
        VoiceState(
            VoiceRecorder(context.applicationContext),
            onRecorded = { recorded(it) },
            onFailure = { messenger.show(it) },
            failedText = failed,
        )
    }
    DisposableEffect(state) { onDispose { state.cancel() } }
    // Nothing records in the background.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { state.cancel() }
    LaunchedEffect(state.recording) {
        while (state.recording) {
            state.tick()
            delay(VoiceState.TICK_MILLIS)
        }
    }
    return state
}

/** The microphone button: starts a recording, asking for permission first if it must. */
@Composable
internal fun rememberStartRecording(state: VoiceState): () -> Unit {
    val context = LocalContext.current
    val messenger = rememberMessenger()
    val denied = stringResource(R.string.feature_messages_voice_denied)
    val settingsLabel = stringResource(R.string.feature_messages_permission_open_settings)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) state.begin() else messenger.show(denied, settingsLabel) { openAppSettings(context) }
    }
    return {
        val held = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (held) state.begin() else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
}

/** What fills the field while recording: the bin, a pulsing dot with the time, and the level meter. */
@Composable
internal fun RecordingBar(state: VoiceState, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val seconds = state.elapsedMillis / MILLIS
    val time = formatElapsed(seconds)
    val label = stringResource(R.string.feature_messages_voice_recording, time)
    Row(
        modifier.heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ParloIconButton(
            icon = ParloIcons.Trash,
            contentDescription = stringResource(R.string.feature_messages_voice_cancel),
            onClick = {
                haptics.reject()
                state.cancel()
            },
            tint = MaterialTheme.colorScheme.error,
        )
        RecordingDot()
        Text(
            time,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { contentDescription = label },
        )
        LevelMeter(state.levels, Modifier.weight(1f).padding(horizontal = 8.dp).heightIn(min = 28.dp))
    }
}

@Composable
private fun RecordingDot() {
    val transition = rememberInfiniteTransition(label = "recording dot")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "pulse",
    )
    Box(
        Modifier
            .size(10.dp)
            .graphicsLayer { alpha = pulse }
            .background(MaterialTheme.colorScheme.error, CircleShape),
    )
}

/** Rounded bars, one per recent reading, that glide to their height. */
@Composable
private fun LevelMeter(levels: List<Float>, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val heights = levels.map { level ->
        animateFloatAsState(
            targetValue = level,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
            label = "level",
        ).value
    }
    Canvas(modifier.fillMaxWidth()) {
        val slot = size.width / heights.size
        val bar = slot * 0.55f
        heights.forEachIndexed { i, level ->
            // Quiet is a small dot, never nothing, so the meter always reads as a meter.
            val h = (size.height * level).coerceAtLeast(bar)
            drawRoundRect(
                color,
                topLeft = Offset(i * slot + (slot - bar) / 2, (size.height - h) / 2),
                size = Size(bar, h),
                cornerRadius = CornerRadius(bar / 2),
            )
        }
    }
}

private const val MILLIS = 1000L
