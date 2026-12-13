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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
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
internal class CrossActivityBack(
    private val scope: CoroutineScope,
    /** The radius, in pixels, the moving screens' corners take; read once per gesture. */
    private val cornerRadius: () -> Float,
) {
    private var phase by mutableStateOf(Phase.Idle)

    /** The screen being left, while a gesture runs or settles. */
    var closingKey: Any? by mutableStateOf(null)
        private set

    /** The screen being returned to, while a gesture runs or settles. */
    var enteringKey: Any? by mutableStateOf(null)
        private set

    /** The outline of the moving screens: the display's own rounded corners. */
    var cornerShape: Shape = RectangleShape
        private set

    private var swipeEdge = BackEventCompat.EDGE_LEFT
    private val fromRightEdge get() = swipeEdge == BackEventCompat.EDGE_RIGHT
    private var touchStartY = 0f

    // The eased progress the finger gives, plus what is left of the difference to where the screens
    // were when a gesture picks up one that was still springing back.
    private var gestureProgress by mutableFloatStateOf(0f)
    private var carry by mutableFloatStateOf(0f)
    private val progress get() = (gestureProgress + carry).coerceIn(0f, 1f)
    private var dragY by mutableFloatStateOf(0f)
    private var time by mutableFloatStateOf(0f)
    private var flingScale by mutableFloatStateOf(1f)
    private val velocity = VelocityTracker1D(isDataDifferential = false)
    private var animation: Job? = null

    /** Set while the current gesture is not followed: it began while a release was still playing, or the screens changed under it. */
    private var ignoring = false

    /** A back that arrived while a release was still playing, carried out once it ends. */
    private var queuedPop: (() -> Unit)? = null

    // The last frame worked out, reused by everything that draws it in the same frame.
    private var cached: BackFrame? = null
    private var cachedPhase = Phase.Idle
    private var cachedBounds = Size.Zero
    private var cachedDensity = 0f
    private var cachedProgress = 0f
    private var cachedDragY = 0f
    private var cachedTime = 0f
    private var cachedFling = 0f

    /** Whether the screen with [key] is being swiped away, so the one beneath it must be drawn. */
    fun reveals(key: Any): Boolean = phase != Phase.Idle && key == closingKey

    /** Whether the screen with [key] is one of the two a gesture is moving. */
    fun moves(key: Any): Boolean = phase != Phase.Idle && (key == closingKey || key == enteringKey)

    /**
     * Whether the screen with [key] is only being shown under a gesture, not yet returned to, so it
     * must take no touches and stay hidden from TalkBack.
     */
    fun shows(key: Any): Boolean = (phase == Phase.Gesture || phase == Phase.Settling) && key == enteringKey

    /** Whether the screen with [key] was just let go of, and is being popped by the gesture. */
    fun isLeaving(key: Any): Boolean = phase == Phase.Leaving && key == closingKey

    /** Where the screens are this frame, or null when no gesture is running. */
    fun frame(bounds: Size, density: Density): BackFrame? {
        val phase = phase
        // Every input is read on each call, so whoever draws with it redraws when one changes.
        val progress = progress
        val dragY = dragY
        val time = time
        val flingScale = flingScale
        if (phase == Phase.Idle) return null
        val cachedFrame = cached
        if (cachedFrame != null && phase == cachedPhase && bounds == cachedBounds &&
            density.density == cachedDensity && progress == cachedProgress && dragY == cachedDragY &&
            time == cachedTime && flingScale == cachedFling
        ) {
            return cachedFrame
        }
        val margin = with(density) { EDGE_MARGIN.toPx() }
        val enteringOffset = with(density) { ENTERING_OFFSET.toPx() }
        val frame = if (phase == Phase.Leaving) {
            CrossActivityBackMotion.committed(
                bounds,
                fromRightEdge,
                progress,
                dragY,
                margin,
                enteringOffset,
                time,
                flingScale,
            )
        } else {
            CrossActivityBackMotion.gesture(bounds, fromRightEdge, progress, dragY, margin, enteringOffset)
        }
        cached = frame
        cachedPhase = phase
        cachedBounds = bounds
        cachedDensity = density.density
        cachedProgress = progress
        cachedDragY = dragY
        cachedTime = time
        cachedFling = flingScale
        return frame
    }

    /**
     * A back gesture or press is starting. One that starts while the last release is still playing
     * is not followed (its back is carried out once the release ends), so the screens never jump.
     */
    fun prepare() {
        ignoring = phase == Phase.Leaving
    }

    /**
     * The finger moved during a back gesture from the screen [closing] to [entering] (null if
     * there is none, when the gesture only plays the plain pop).
     */
    fun move(event: BackEventCompat, closing: Any, entering: Any?) {
        if (ignoring || entering == null) return
        if (phase != Phase.Gesture) start(event, closing, entering)
        gestureProgress = eased(event)
        dragY = event.touchY - touchStartY
        val at = event.frameTimeMillis.takeIf { it > 0L } ?: SystemClock.uptimeMillis()
        velocity.addDataPoint(at, progress)
    }

    /** The gesture was cancelled: the screens spring back into place. */
    fun cancel() {
        if (ignoring || phase != Phase.Gesture) return
        settleFromHere()
        phase = Phase.Settling
        animation = scope.launch {
            animate(gestureProgress, 0f, animationSpec = settleSpring) { value, _ -> gestureProgress = value }
            finish()
        }
    }

    /**
     * The back gesture completed, or a back press (with no gesture) happened: [pop] now, and play
     * the rest of a gesture's motion over the pop. A back that arrives while a release is still
     * playing waits for it.
     */
    fun complete(pop: () -> Unit) {
        when {
            ignoring && phase == Phase.Leaving -> queuedPop = pop

            // A press while the screens spring back sends them on from where they are.
            !ignoring && (phase == Phase.Gesture || phase == Phase.Settling) -> leave(pop)

            else -> pop()
        }
    }

    /**
     * The screen on top is now [key]: if the back stack changed under a gesture (a screen closed
     * itself, say), the gesture lets go of the screens at once and isn't followed any further.
     */
    fun onTopChanged(key: Any) {
        if ((phase == Phase.Gesture || phase == Phase.Settling) && key != closingKey) {
            ignoring = phase == Phase.Gesture
            finish()
        }
    }

    private fun start(event: BackEventCompat, closing: Any, entering: Any) {
        val resuming = phase == Phase.Settling && closing == closingKey && entering == enteringKey
        animation?.cancel()
        animation = null
        velocity.resetTracking()
        if (resuming) {
            // Picks up the screens where the spring back has got to, rather than snapping them to
            // where the new gesture's own progress would put them, and eases into it.
            carry = progress - eased(event)
            touchStartY = event.touchY - dragY
            animation = scope.launch {
                animate(carry, 0f, animationSpec = settleSpring) { value, _ -> carry = value }
            }
        } else {
            swipeEdge = event.swipeEdge
            touchStartY = event.touchY
            gestureProgress = 0f
            carry = 0f
            dragY = 0f
            cornerShape = RoundedCornerShape(cornerRadius())
            closingKey = closing
            enteringKey = entering
        }
        time = 0f
        flingScale = 1f
        phase = Phase.Gesture
    }

    /** Folds what is left of a carried difference into the progress, and stops easing it out. */
    private fun settleFromHere() {
        animation?.cancel()
        animation = null
        gestureProgress = progress
        carry = 0f
    }

    /** The finger let go to go back: pop now, and play the rest of the motion over the pop. */
    private fun leave(pop: () -> Unit) {
        settleFromHere()
        // A quick flick shrinks both screens a little further, and they bounce back as they settle.
        val edgeSwipe = swipeEdge == BackEventCompat.EDGE_LEFT || swipeEdge == BackEventCompat.EDGE_RIGHT
        var flingVelocity = runCatching { velocity.calculateVelocity() }.getOrDefault(0f) *
            SPRING_SCALE * (1f - CrossActivityBackMotion.MAX_SCALE) * if (edgeSwipe) EDGE_FLING_FACTOR else 1f
        if (phase == Phase.Settling) flingVelocity = 0f
        if (gestureProgress < LOW_PROGRESS) flingVelocity = max(flingVelocity, DEFAULT_FLING_VELOCITY)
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
            queuedPop?.let { queued ->
                queuedPop = null
                queued()
            }
        }
    }

    /** Ends any gesture at once, leaving both screens in place. */
    private fun finish() {
        animation?.cancel()
        animation = null
        phase = Phase.Idle
        closingKey = null
        enteringKey = null
        cached = null
    }

    private fun eased(event: BackEventCompat): Float =
        CrossActivityBackMotion.gestureEasing.transform(event.progress.coerceIn(0f, 1f))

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
