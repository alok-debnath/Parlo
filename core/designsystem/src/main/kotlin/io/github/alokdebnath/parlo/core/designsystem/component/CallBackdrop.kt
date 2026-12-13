package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
 * The call screen's background: a near-black base with slow-moving glows of blue, violet and
 * teal. The motion is read only while drawing, so it never recomposes. [animate] false draws it
 * still, for small previews.
 */
@Composable
fun Modifier.callBackdrop(animate: Boolean = true): Modifier {
    val drift: State<Float> = if (animate) {
        rememberInfiniteTransition(label = "aurora").animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(DRIFT_MILLIS, easing = LinearEasing), RepeatMode.Restart),
            label = "drift",
        )
    } else {
        remember { StillState }
    }
    return drawBehind { drawAurora(drift.value) }
}

private object StillState : State<Float> {
    override val value: Float = 0f
}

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
