package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.model.MessagingSettings
import kotlin.math.abs

/** How large the chat's text is, as a multiple of the normal size; bubbles read it as they draw. */
internal val LocalChatTextScale = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(1f) }

/**
 * Two fingers pinching scale the chat's text, between the sizes Settings → Messages allows.
 * [scale] is the current size; [onScale] gets each size while the fingers move, and [onEnd] the
 * final one when they lift. The gesture only takes over once two fingers move apart or together,
 * so one finger still scrolls, taps and long-presses.
 */
@Composable
internal fun Modifier.pinchToZoomText(scale: () -> Float, onScale: (Float) -> Unit, onEnd: (Float) -> Unit): Modifier {
    val currentScale = rememberUpdatedState(scale)
    val scaled = rememberUpdatedState(onScale)
    val ended = rememberUpdatedState(onEnd)
    val haptics = rememberHaptics()
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val start = currentScale.value()
            var zoom = 1f
            var pinching = false
            var last = start
            var atLimit = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val fingers = event.changes.count { it.pressed }
                if (fingers >= 2 && !pinching) {
                    // A second finger ends any long-press waiting underneath, which cancels when it sees consumption.
                    event.changes.forEach { if (it.changedToDown()) it.consume() }
                }
                if (fingers >= 2) {
                    zoom *= event.calculateZoom()
                    if (!pinching && abs(zoom - 1f) > PINCH_START) {
                        // The size follows from the moment the pinch is clear, so it starts without a jump.
                        pinching = true
                        zoom = 1f
                    }
                    if (pinching) {
                        last = (start * zoom).coerceIn(MessagingSettings.TEXT_SCALES)
                        scaled.value(last)
                        val limit = last == MessagingSettings.TEXT_SCALES.start ||
                            last == MessagingSettings.TEXT_SCALES.endInclusive
                        if (limit && !atLimit) haptics.tick()
                        atLimit = limit
                    }
                }
                // The list underneath must not scroll or select until every finger is up, even a lone one left.
                if (pinching) event.changes.forEach { if (it.positionChanged() || it.changedToUp()) it.consume() }
            } while (event.changes.any { it.pressed })
            if (pinching) ended.value(last)
        }
    }
}

/** The fingers' span must change by this fraction before a two-finger touch counts as a pinch. */
private const val PINCH_START = 0.04f
