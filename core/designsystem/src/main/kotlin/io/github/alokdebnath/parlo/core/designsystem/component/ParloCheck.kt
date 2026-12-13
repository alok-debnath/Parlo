package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion

/**
 * One UI's round check: an outlined circle that fills with the accent, and a tick that springs in,
 * when [checked]. Purely visual: the row or button around it handles the tap and the semantics.
 * [onPhoto] gives it a dark disc and a white ring, so it stays visible over a picture.
 */
@Composable
fun ParloCheck(checked: Boolean, modifier: Modifier = Modifier, size: Dp = 22.dp, onPhoto: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(
        if (checked) colors.primary else Color.Transparent,
        ParloMotion.standard(),
        label = "check fill",
    )
    val ring by animateColorAsState(
        when {
            checked -> colors.primary
            onPhoto -> Color.White
            else -> colors.onSurfaceVariant.copy(alpha = RING_ALPHA)
        },
        ParloMotion.standard(),
        label = "check ring",
    )
    val tick by animateFloatAsState(if (checked) 1f else 0f, ParloMotion.bouncy(), label = "check tick")
    Box(
        modifier
            .size(size)
            .drawBehind {
                val stroke = RING_WIDTH.toPx()
                if (onPhoto) drawCircle(PHOTO_SCRIM)
                drawCircle(fill)
                drawCircle(ring, radius = (this.size.minDimension - stroke) / 2f, style = Stroke(stroke))
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            ParloIcons.Check,
            contentDescription = null,
            tint = colors.onPrimary,
            modifier = Modifier
                .size(size * TICK_SCALE)
                .graphicsLayer {
                    scaleX = tick.coerceAtLeast(0f)
                    scaleY = tick.coerceAtLeast(0f)
                    alpha = tick.coerceIn(0f, 1f)
                },
        )
    }
}

private val RING_WIDTH = 1.5.dp
private const val RING_ALPHA = 0.6f
private const val TICK_SCALE = 0.62f
private val PHOTO_SCRIM = Color(0x66000000)
