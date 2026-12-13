package io.github.alokdebnath.parlo.navigation

import android.os.Build
import android.os.SystemClock
import android.view.RoundedCorner
import android.view.View
import androidx.activity.BackEventCompat
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.util.VelocityTracker1D
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The back gesture between two screens, drawn as Android draws it between two activities (see
 * [CrossActivityBackMotion]): the screen being left becomes a rounded card that shrinks and
 * follows the finger over a dimmed view of the screen beneath, and letting go slides the card
 * away as the screen beneath grows back.
 *
 * Navigation 3's own predictive back can only play one transition forward and backward, so the
 * gesture is tracked here instead: [ScreenStackSceneStrategy] draws the screen beneath while the
 * gesture runs, [rememberScreenCardDecorator] moves each screen, and the back stack is popped the
 * moment the finger lets go, with [ScreenTransitions.afterGesture] so the navigation itself adds
 * no motion of its own.
 */
@Stable
internal class CrossActivityBack(private val scope: CoroutineScope) {
    private var phase by mutableStateOf(Phase.Idle)

    /** The screen being left, while a gesture runs or settles. */
    var closingKey: Any? by mutableStateOf(null)
        private set

    /** The screen being returned to, while a gesture runs or settles. */
    var enteringKey: Any? by mutableStateOf(null)
        private set

    private var swipeEdge = BackEventCompat.EDGE_LEFT
    private val fromRightEdge get() = swipeEdge == BackEventCompat.EDGE_RIGHT
    private var touchStartY = 0f
    private var progress by mutableFloatStateOf(0f)
    private var dragY by mutableFloatStateOf(0f)
    private var time by mutableFloatStateOf(0f)
    private var flingScale by mutableFloatStateOf(1f)
    private val velocity = VelocityTracker1D(isDataDifferential = false)
    private var animation: Job? = null

    /** Whether the screen with [key] is being swiped away, so the one beneath it must be drawn. */
    fun reveals(key: Any): Boolean = phase != Phase.Idle && key == closingKey

    /** Whether the screen with [key] is one of the two a gesture is moving. */
    fun moves(key: Any): Boolean = phase != Phase.Idle && (key == closingKey || key == enteringKey)

    /** Whether the screen with [key] was just let go of, and is being popped by the gesture. */
    fun isLeaving(key: Any): Boolean = phase == Phase.Leaving && key == closingKey

    /** Where the screens are this frame, or null when no gesture is running. */
    fun frame(bounds: Size, density: Density): BackFrame? {
        val margin = with(density) { EDGE_MARGIN.toPx() }
        val enteringOffset = with(density) { ENTERING_OFFSET.toPx() }
        return when (phase) {
            Phase.Idle -> null

            Phase.Gesture, Phase.Settling ->
                CrossActivityBackMotion.gesture(bounds, fromRightEdge, progress, dragY, margin, enteringOffset)

            Phase.Leaving -> CrossActivityBackMotion.committed(
                bounds,
                fromRightEdge,
                progress,
                dragY,
                margin,
                enteringOffset,
                time,
                flingScale,
            )
        }
    }

    /** A back gesture or press is starting: whatever the last gesture was still doing ends. */
    fun prepare() {
        finish()
    }

    /**
     * The finger moved during a back gesture from the screen [closing] to [entering] (null if
     * there is none, when the gesture only plays the plain pop).
     */
    fun move(event: BackEventCompat, closing: Any, entering: Any?) {
        if (entering == null) return
        if (phase != Phase.Gesture) start(event, closing, entering)
        progress = CrossActivityBackMotion.gestureEasing.transform(event.progress.coerceIn(0f, 1f))
        dragY = event.touchY - touchStartY
        val at = event.frameTimeMillis.takeIf { it > 0L } ?: SystemClock.uptimeMillis()
        velocity.addDataPoint(at, progress)
    }

    /** The gesture was cancelled: the screens spring back into place. */
    fun cancel() {
        if (phase != Phase.Gesture) return
        phase = Phase.Settling
        animation = scope.launch {
            animate(progress, 0f, animationSpec = settleSpring) { value, _ -> progress = value }
            finish()
        }
    }

    /**
     * The back gesture completed, or a back press (with no gesture) happened: [pop] now, and play
     * the rest of a gesture's motion over the pop.
     */
    fun complete(pop: () -> Unit) {
        if (phase != Phase.Gesture) {
            pop()
            return
        }
        leave(pop)
    }

    private fun start(event: BackEventCompat, closing: Any, entering: Any) {
        swipeEdge = event.swipeEdge
        touchStartY = event.touchY
        velocity.resetTracking()
        progress = 0f
        dragY = 0f
        time = 0f
        flingScale = 1f
        closingKey = closing
        enteringKey = entering
        phase = Phase.Gesture
    }

    /** The finger let go to go back: pop now, and play the rest of the motion over the pop. */
    private fun leave(pop: () -> Unit) {
        // A quick flick shrinks both screens a little further, and they bounce back as they settle.
        val edgeSwipe = swipeEdge == BackEventCompat.EDGE_LEFT || swipeEdge == BackEventCompat.EDGE_RIGHT
        var flingVelocity = runCatching { velocity.calculateVelocity() }.getOrDefault(0f) *
            SPRING_SCALE * (1f - CrossActivityBackMotion.MAX_SCALE) * if (edgeSwipe) EDGE_FLING_FACTOR else 1f
        if (progress < LOW_PROGRESS) flingVelocity = max(flingVelocity, DEFAULT_FLING_VELOCITY)
        flingVelocity = flingVelocity.coerceIn(0f, MAX_FLING_VELOCITY)
        phase = Phase.Leaving
        pop()
        animation = scope.launch {
            launch {
                animate(
                    initialValue = SPRING_SCALE,
                    targetValue = SPRING_SCALE,
                    initialVelocity = -flingVelocity,
                    animationSpec = flingSpring,
                ) { value, _ -> flingScale = min(value / SPRING_SCALE, 1f) }
            }
            animate(0f, 1f, animationSpec = postCommit) { value, _ -> time = value }
            finish()
        }
    }

    /** Ends any gesture at once, leaving both screens in place. */
    private fun finish() {
        animation?.cancel()
        animation = null
        phase = Phase.Idle
        closingKey = null
        enteringKey = null
    }

    private enum class Phase { Idle, Gesture, Settling, Leaving }
}

/**
 * One screen at a time, as Navigation 3 draws it by default, except that while [back] runs a
 * gesture away from it, the screen beneath it is drawn under it too.
 */
internal class ScreenStackSceneStrategy<T : Any>(private val back: CrossActivityBack) : SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T> =
        ScreenStackScene(entries.last(), entries.dropLast(1), back)
}

private class ScreenStackScene<T : Any>(
    val entry: NavEntry<T>,
    override val previousEntries: List<NavEntry<T>>,
    private val back: CrossActivityBack,
) : Scene<T> {
    override val key: Any = entry.contentKey
    override val entries: List<NavEntry<T>> = listOf(entry)
    override val content: @Composable () -> Unit = {
        // Drawn until the screen it returns to is drawn by its own scene (Navigation 3 then skips
        // it here), so it never drops out for a frame.
        val beneath = previousEntries.lastOrNull()
        if (beneath != null && back.reveals(key)) beneath.Content()
        entry.Content()
    }

    override fun equals(other: Any?): Boolean = this === other ||
        (other is ScreenStackScene<*> && entry == other.entry && previousEntries == other.previousEntries)

    override fun hashCode(): Int = entry.hashCode() * 31 + previousEntries.hashCode()

    override fun toString(): String = "ScreenStackScene(entry=$entry, previousEntries=$previousEntries)"
}

/**
 * The radius of the display's own rounded corners, which the moving screens take, as the system's
 * own back animation does; a typical radius where the display doesn't say.
 */
internal fun View.windowCornerRadius(density: Density): Float {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val insets = rootWindowInsets
        val radii = listOf(
            RoundedCorner.POSITION_TOP_LEFT,
            RoundedCorner.POSITION_TOP_RIGHT,
            RoundedCorner.POSITION_BOTTOM_LEFT,
            RoundedCorner.POSITION_BOTTOM_RIGHT,
        ).mapNotNull { insets?.getRoundedCorner(it)?.radius }
        if (radii.isNotEmpty()) return radii.min().toFloat()
    }
    return with(density) { FALLBACK_CORNER.toPx() }
}

/** The gap kept between the screen being left and the screen's edges (cross_task_back_vertical_margin). */
private val EDGE_MARGIN = 8.dp

/** How far left the screen returned to starts (cross_activity_back_entering_start_offset). */
private val ENTERING_OFFSET = 96.dp

private val FALLBACK_CORNER = 28.dp

// The momentum of a flick, as the system's back animation measures it: in hundredths of the
// screens' scale per second.
private const val SPRING_SCALE = 100f
private const val EDGE_FLING_FACTOR = 2f
private const val LOW_PROGRESS = 0.1f
private const val DEFAULT_FLING_VELOCITY = 120f
private const val MAX_FLING_VELOCITY = 1000f

private val postCommit = tween<Float>(
    CrossActivityBackMotion.POST_COMMIT_MILLIS,
    easing = CrossActivityBackMotion.postCommitEasing,
)
private val flingSpring = spring<Float>(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow)
private val settleSpring = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium,
    visibilityThreshold = 0.001f,
)
