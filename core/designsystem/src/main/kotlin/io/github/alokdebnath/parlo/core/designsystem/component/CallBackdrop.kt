package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

private val AuroraBase = Color(0xFF070A14)

/** Soft glows of colour, each drifting slowly around its home point. */
private data class Glow(val color: Color, val x: Float, val y: Float, val radius: Float, val phase: Float)

private val AuroraGlows = listOf(
    Glow(Color(0xFF2F5BFF).copy(alpha = 0.50f), x = 0.15f, y = 0.12f, radius = 0.95f, phase = 0f),
    Glow(Color(0xFF8A3FFC).copy(alpha = 0.36f), x = 0.95f, y = 0.42f, radius = 0.85f, phase = 2.1f),
    Glow(Color(0xFF00A99D).copy(alpha = 0.30f), x = 0.25f, y = 0.92f, radius = 0.9f, phase = 4.2f),
    // A smaller glow wandering behind the call controls, so their see-through glass has colour behind it.
    Glow(Color(0xFF5B6CFF).copy(alpha = 0.26f), x = 0.78f, y = 0.8f, radius = 0.6f, phase = 1.2f),
)

private const val DRIFT_MILLIS = 24_000

/**
 * The pause between the glows' moves: with the frame each one waits for, about 18 steps a second.
 * They drift a few pixels a second and are soft all over, so that looks as smooth as 60 steps
 * while redrawing the full screen less than a third as often.
 */
private const val DRIFT_STEP_MILLIS = 40L

/**
 * The call screen's background: a near-black base with slow-moving glows of blue, violet and
 * teal. The motion is read only while drawing, so it never recomposes. [animate] false draws it
 * still, for small previews.
 */
@Composable
fun Modifier.callBackdrop(animate: Boolean = true): Modifier {
    val drift = remember { mutableFloatStateOf(0f) }
    if (animate) {
        LaunchedEffect(Unit) {
            val start = withFrameMillis { it }
            while (true) {
                withFrameMillis { now ->
                    drift.floatValue = ((now - start) % DRIFT_MILLIS) / DRIFT_MILLIS.toFloat() * FULL_TURN
                }
                delay(DRIFT_STEP_MILLIS)
            }
        }
    }
    return drawBehind { drawAurora(drift.floatValue) }
}

private const val FULL_TURN = (2 * PI).toFloat()

private fun DrawScope.drawAurora(t: Float) {
    drawRect(AuroraBase)
    val unit = size.minDimension
    AuroraGlows.forEach { glow ->
        val center = Offset(
            x = size.width * glow.x + unit * 0.12f * cos(t + glow.phase),
            y = size.height * glow.y + unit * 0.10f * sin(t * 2 + glow.phase),
        )
        val radius = unit * glow.radius
        drawCircle(
            brush = Brush.radialGradient(listOf(glow.color, Color.Transparent), center, radius),
            radius = radius,
            center = center,
        )
    }
}
