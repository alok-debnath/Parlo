package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The message just sent, flying from the text field to its place in the chat, as in iMessage. The
 * field reports where its text was ([launch]); the new bubble, once it shows, claims the flight
 * ([claims]) and reports where it sits ([land]); [FlyingMessage] draws the text moving and turning
 * into the bubble, and the bubble itself stays hidden until it arrives.
 */
@Stable
internal class MessageFlight {
    var active: Flight? by mutableStateOf(null)
        private set

    class Flight(val text: String, val from: Rect, val startedAt: Long, val existing: Set<Any>) {
        var to: Rect? by mutableStateOf(null)
        internal var claimedBy: Any? = null
    }

    /** Starts a flight from the field's text at [from]; [existing] are the bubbles already shown, which can't be it. */
    fun launch(text: String, from: Rect, existing: Set<Any>) {
        if (from.isEmpty || text.isBlank()) return
        active = Flight(text.trim(), from, System.currentTimeMillis(), existing)
    }

    /** The message didn't go after all: the text just fades where it is. */
    fun cancel() {
        active?.to = null
        active?.claimedBy = CANCELLED
    }

    /**
     * Whether the bubble keyed [key], an outgoing message reading [text] stored at [dateMillis], is
     * the one in flight: the first matching bubble claims it, and stays hidden until it lands.
     */
    fun claims(key: Any, text: String, dateMillis: Long): Boolean {
        val flight = active ?: return false
        if (flight.claimedBy == key) return true
        if (flight.claimedBy != null || key in flight.existing || text.trim() != flight.text ||
            dateMillis < flight.startedAt - CLOCK_SLACK_MS
        ) {
            return false
        }
        flight.claimedBy = key
        return true
    }

    /**
     * Where the claimed bubble sits, in window coordinates. It keeps reporting while the flight is
     * on, as the list scrolls it into view and the composer settles; the flight follows.
     */
    fun land(key: Any, bounds: Rect) {
        val flight = active ?: return
        if (flight.claimedBy == key && !bounds.isEmpty) flight.to = bounds
    }

    fun finish(flight: Flight) {
        if (active === flight) active = null
    }

    private companion object {
        /** The store may date a message a moment before Send was tapped. */
        const val CLOCK_SLACK_MS = 5_000L
        private val CANCELLED = Any()
    }
}

/**
 * Draws the message in flight over the chat: from the text field's text, in its colour, to the new
 * bubble, in the bubble's ([colors], the conversation's theme). It waits briefly for the bubble to
 * show; if none does (it went as a scheduled message, say), it fades where it is.
 */
@Composable
internal fun FlyingMessage(flight: MessageFlight, colors: BubbleColors, modifier: Modifier = Modifier) {
    val current = flight.active ?: return
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val progress = remember(current) { Animatable(0f) }
    val fade = remember(current) { Animatable(1f) }
    LaunchedEffect(current) {
        val target = withTimeoutOrNull(WAIT_FOR_BUBBLE_MS) { snapshotFlow { current.to }.filterNotNull().first() }
            .takeIf { current.claimedBy != null }
        if (target == null) {
            fade.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
        } else {
            progress.animateTo(1f, spring(dampingRatio = FLIGHT_DAMPING, stiffness = FLIGHT_STIFFNESS))
        }
        flight.finish(current)
    }
    val bubbleColor = colors.bubble
    val shape = remember { BubbleShape(mine = true, tail = true, first = true) }
    val textColor = lerp(MaterialTheme.colorScheme.onSurface, colors.onBubble, progress.value)
    // Only a picture of the message: TalkBack reads the real bubble, once it is there.
    Box(modifier.fillMaxSize().clearAndSetSemantics {}.onGloballyPositioned { origin = it.positionInWindow() }) {
        val to = current.to ?: current.from
        val bounds = lerp(current.from, to, progress.value).translate(-origin)
        val width = with(density) { bounds.width.toDp() }
        val height = with(density) { bounds.height.toDp() }
        Box(
            Modifier
                .offset { IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()) }
                .requiredSize(width, height)
                .graphicsLayer { alpha = fade.value }
                // The bubble's own shape, tail and all, filling in around the text as it rises.
                .clip(shape)
                .drawBehind { drawRect(bubbleColor, alpha = progress.value) }
                // The text starts exactly where it sat in the field, and settles where the bubble puts it.
                .padding(
                    start = lerp(0.dp, BUBBLE_PADDING, progress.value),
                    end = lerp(0.dp, BUBBLE_PADDING + BubbleShape.TAIL, progress.value),
                    top = lerp(0.dp, BUBBLE_PADDING_V, progress.value),
                ),
        ) {
            Text(current.text, style = MaterialTheme.typography.bodyLarge, color = textColor)
        }
    }
}

private val BUBBLE_PADDING = 14.dp
private val BUBBLE_PADDING_V = 9.dp
private const val WAIT_FOR_BUBBLE_MS = 900L
private const val FLIGHT_DAMPING = 0.82f
private const val FLIGHT_STIFFNESS = 320f
