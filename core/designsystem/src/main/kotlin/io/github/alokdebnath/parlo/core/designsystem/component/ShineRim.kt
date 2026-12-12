package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A hairline rim lit from above, as One UI 8.5 draws around its floating bars: bright along the
 * top edge, fading to almost nothing at the bottom, like light catching the edge of glass.
 * Stronger on dark themes, where the edge would otherwise disappear.
 */
@Composable
fun Modifier.shineRim(shape: Shape, width: Dp = 1.dp, strength: Float = 1f): Modifier {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val top = if (dark) 0.32f else 0.9f
    val bottom = if (dark) 0.04f else 0.12f
    val light = if (dark) Color.White else Color.White
    val shade = if (dark) Color.White else Color.Black
    return border(
        width = width,
        brush = Brush.verticalGradient(
            0f to light.copy(alpha = top * strength),
            0.45f to light.copy(alpha = top * strength * 0.35f),
            1f to shade.copy(alpha = bottom * strength),
        ),
        shape = shape,
    )
}
