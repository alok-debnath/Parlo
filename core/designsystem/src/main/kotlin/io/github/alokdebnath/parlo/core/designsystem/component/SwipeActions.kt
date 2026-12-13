package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** One action revealed by swiping a row. */
data class SwipeAction(
    val icon: ImageVector,
    val label: String,
    val color: Color,
    /** The icon's colour; unspecified picks dark or white, whichever reads on [color]. */
    val contentColor: Color = Color.Unspecified,
    val onTrigger: () -> Unit,
)

/**
 * Which row of a list has its actions showing: opening one closes the one before, so only one
 * row is ever open. A list provides one through [LocalOpenSwipeRow]; rows share the default
 * otherwise.
 */
@Stable
class OpenSwipeRow {
    internal var open: Any? by mutableStateOf(null)

    /** Closes whichever row is open, for instance when the list scrolls. */
    fun closeAll() {
        open = null
    }
}

val LocalOpenSwipeRow = staticCompositionLocalOf { OpenSwipeRow() }

/**
 * A list row whose actions are revealed by a swipe and then tapped, so a stray swipe never calls
 * anyone: swipe right to show [startAction] (call), left to show [endAction] (message). The row
 * settles open with the action as a round button in its colour, growing in as the row slides;
 * tapping it runs the action and closes the row, and tapping the row while open just closes it.
 * Coming back to the app closes it too. TalkBack gets both actions as custom actions.
 */
@Composable
fun SwipeActionsRow(
    startAction: SwipeAction?,
    endAction: SwipeAction?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** The row's own fill, drawn under its content so the action shows only in the gap it opens. */
    background: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val openRow = LocalOpenSwipeRow.current
    val self = remember { Any() }
    val start by rememberUpdatedState(startAction)
    val end by rememberUpdatedState(endAction)
    // Offsets are logical: positive reveals the start action, whichever way the screen reads.
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    // Drags move the row at once; only settling animates, in its own job that a new drag cancels,
    // so a late drag update can never interrupt the settle and leave the row half open.
    var offsetValue by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    var settleTarget by remember { mutableStateOf<Float?>(null) }
    val reveal = with(LocalDensity.current) { REVEAL_WIDTH.toPx() }

    fun settle(to: Float, velocity: Float = 0f) {
        settling?.cancel()
        settleTarget = to
        settling = scope.launch {
            animate(offsetValue, to, velocity, ParloMotion.gentle()) { value, _ -> offsetValue = value }
        }
    }

    fun close(velocity: Float = 0f) {
        if (openRow.open === self) openRow.open = null
        settle(0f, velocity)
    }
    // Another row opening, or the list asking, closes this one, unless this one is already closing.
    LaunchedEffect(openRow, self) {
        snapshotFlow { openRow.open !== self }
            .distinctUntilChanged()
            .collect { elsewhere -> if (elsewhere && offsetValue != 0f && settleTarget != 0f) settle(0f) }
    }
    // A row that is switched off while open (a selection started, say) closes rather than staying stuck.
    LaunchedEffect(enabled) {
        if (!enabled && offsetValue != 0f && settleTarget != 0f) close()
    }
    // A row that leaves the list (scrolled away, deleted) doesn't stay recorded as the open one.
    DisposableEffect(openRow, self) {
        onDispose { if (openRow.open === self) openRow.open = null }
    }
    // Back from a call or a message, nothing is left open.
    LifecycleResumeEffect(Unit) {
        if (offsetValue != 0f && settleTarget != 0f) close()
        onPauseOrDispose {}
    }

    val isOpen by remember { derivedStateOf { offsetValue != 0f } }
    val direction by remember { derivedStateOf { offsetValue.sign.toInt() } }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                customActions = listOfNotNull(startAction, endAction).map { action ->
                    CustomAccessibilityAction(action.label) {
                        // Whatever row is open closes first, as a tap on a revealed button would.
                        openRow.closeAll()
                        action.onTrigger()
                        true
                    }
                }
            },
    ) {
        // The action sits behind the row, in the gap the swipe opens.
        val shown = when {
            direction > 0 -> startAction
            direction < 0 -> endAction
            else -> null
        }
        if (shown != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(horizontal = 12.dp),
                contentAlignment = if (direction > 0) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Box(
                    Modifier
                        .width(REVEAL_WIDTH - 24.dp)
                        .graphicsLayer {
                            // Grows in as the row slides; full size once the row is open.
                            val progress = (abs(offsetValue) / reveal).coerceIn(0f, 1f)
                            scaleX = 0.6f + 0.4f * progress
                            scaleY = scaleX
                            alpha = progress
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(shown.color)
                            .pressable(
                                onClick = {
                                    close()
                                    shown.onTrigger()
                                },
                                role = Role.Button,
                                pressedScale = PressScale.Icon,
                            )
                            .semantics { contentDescription = shown.label },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            shown.icon,
                            contentDescription = null,
                            tint = shown.contentColor.takeOrElse {
                                if (shown.color.luminance() > LIGHT_COLOR) Color.Black else Color.White
                            },
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .offset { IntOffset((offsetValue * sign).roundToInt(), 0) }
                .background(background)
                .draggable(
                    enabled = enabled,
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { rawDelta ->
                        val delta = rawDelta * sign
                        val next = offsetValue + delta
                        val bounded = when {
                            next > 0 && start == null -> 0f

                            next < 0 && end == null -> 0f

                            // Only moving further out past the gap resists, like a rubber band.
                            abs(next) > reveal && abs(next) > abs(offsetValue) -> {
                                // Only the part beyond the gap is damped, so a big delta never jumps.
                                val inside = (reveal - abs(offsetValue)).coerceAtLeast(0f)
                                val moved = abs(delta)
                                val damped = if (moved <= inside) moved else inside + (moved - inside) * RUBBER_BAND
                                offsetValue + damped * delta.sign
                            }

                            else -> next
                        }
                        val opening = abs(offsetValue) < reveal * OPEN_AT && abs(bounded) >= reveal * OPEN_AT
                        if (opening) haptics.tick()
                        offsetValue = bounded
                    },
                    onDragStarted = {
                        settling?.cancel()
                        settleTarget = null
                        openRow.open = self
                    },
                    onDragStopped = { rawVelocity ->
                        val velocity = rawVelocity * sign
                        val flung = abs(velocity) > FLING_VELOCITY
                        val far = abs(offsetValue) >= reveal * OPEN_AT
                        val target = when {
                            offsetValue > 0f && (far || (flung && velocity > 0)) -> reveal
                            offsetValue < 0f && (far || (flung && velocity < 0)) -> -reveal
                            else -> 0f
                        }
                        if (target == 0f) close(velocity) else settle(target, velocity)
                    },
                ),
        ) {
            content()
            // While open, a tap on the row closes it and never reaches the row: this layer sits on
            // top, so the row shows no press or highlight. Drags still reach the swipe above.
            if (isOpen && settleTarget != 0f) {
                Box(
                    Modifier
                        .matchParentSize()
                        .pointerInput(Unit) { detectTapGestures { close() } },
                )
            }
        }
    }
}

/** How wide the gap a swipe opens is: room for the action's round button. */
private val REVEAL_WIDTH = 88.dp

/** Past this share of the gap, letting go leaves the row open. */
private const val OPEN_AT = 0.4f

/** How much of a drag past the gap still moves the row. */
private const val RUBBER_BAND = 0.25f

/** Fills lighter than this luminance take a dark icon. */
private const val LIGHT_COLOR = 0.5f

/** A quick flick opens the row even short of [OPEN_AT], in pixels per second. */
private const val FLING_VELOCITY = 1200f
