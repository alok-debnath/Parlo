package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** One action revealed by swiping a row. */
data class SwipeAction(val icon: ImageVector, val label: String, val color: Color, val onTrigger: () -> Unit)

/**
 * One UI's swipeable list row: swipe right for [startAction] (call), left for [endAction]
 * (message). The row springs back after the action runs. TalkBack gets both as custom actions.
 */
@Composable
fun SwipeActionsRow(
    startAction: SwipeAction?,
    endAction: SwipeAction?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val offset = remember { Animatable(0f) }
    val threshold = with(LocalDensity.current) { 96.dp.toPx() }
    val active = when {
        offset.value > 0 -> startAction
        offset.value < 0 -> endAction
        else -> null
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                customActions = listOfNotNull(startAction, endAction).map { action ->
                    CustomAccessibilityAction(action.label) {
                        action.onTrigger()
                        true
                    }
                }
            },
    ) {
        if (active != null) {
            Box(
                modifier = Modifier.matchParentSize().background(active.color).padding(horizontal = 24.dp),
                contentAlignment = if (offset.value > 0) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(active.icon, contentDescription = null, tint = Color.White)
            }
        }
        Box(
            modifier = Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    enabled = enabled,
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        scope.launch {
                            val next = offset.value + delta
                            val allowed = when {
                                next > 0 && startAction == null -> 0f
                                next < 0 && endAction == null -> 0f
                                else -> next
                            }
                            val crossed = abs(offset.value) < threshold && abs(allowed) >= threshold
                            if (crossed) haptics.threshold()
                            offset.snapTo(allowed)
                        }
                    },
                    onDragStopped = {
                        val action = if (offset.value > 0) startAction else endAction
                        if (abs(offset.value) >= threshold) action?.onTrigger()
                        offset.animateTo(0f, ParloMotion.bouncy())
                    },
                ),
            content = content,
        )
    }
}
