package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRed
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * One UI's incoming-call controls: drag the green circle to answer, the red one to decline.
 * A drag, not a tap, so calls are not answered by accident in a pocket. TalkBack users get
 * plain actions instead.
 */
@Composable
internal fun SwipeToAnswer(onAnswer: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 40.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
    ) {
        SwipeCircle(
            icon = Icons.Filled.Call,
            color = ParloGreen,
            label = stringResource(R.string.feature_incall_answer),
            direction = 1f,
            onTrigger = onAnswer,
        )
        SwipeCircle(
            icon = Icons.Filled.CallEnd,
            color = ParloRed,
            label = stringResource(R.string.feature_incall_decline),
            direction = -1f,
            onTrigger = onDecline,
        )
    }
}

@Composable
private fun SwipeCircle(icon: ImageVector, color: Color, label: String, direction: Float, onTrigger: () -> Unit) {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val threshold = with(LocalDensity.current) { 120.dp.toPx() }
    val progress = (abs(offset.value) / threshold).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .offset { IntOffset(offset.value.roundToInt(), 0) }
            .scale(1f + progress * 0.25f)
            .size(76.dp)
            .background(color, CircleShape)
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    scope.launch {
                        // Only let the circle travel towards the middle of the screen.
                        val next = (offset.value + delta).let {
                            if (direction >
                                0
                            ) {
                                it.coerceAtLeast(0f)
                            } else {
                                it.coerceAtMost(0f)
                            }
                        }
                        offset.snapTo(next)
                    }
                },
                onDragStopped = {
                    if (abs(offset.value) >= threshold) onTrigger() else offset.animateTo(0f)
                },
            )
            .semantics {
                contentDescription = label
                onClick(label) {
                    onTrigger()
                    true
                }
                customActions = listOf(
                    CustomAccessibilityAction(label) {
                        onTrigger()
                        true
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
    }
}
