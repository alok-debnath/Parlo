package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/**
 * How far something floats. Each lift is two shadows, as premium UIs layer them: a close one
 * that grounds the edge and a wide, faint one for depth. Both are soft, so nothing reads as a
 * hard lift.
 */
enum class Lift(
    val nearRadius: Dp,
    val nearAlpha: Float,
    val nearDrop: Dp,
    val farRadius: Dp,
    val farAlpha: Float,
    val farDrop: Dp,
) {
    /** Menus, dialogs and messages close to the content. */
    Low(6.dp, 0.10f, 2.dp, 24.dp, 0.14f, 8.dp),

    /** Bars floating over the page. */
    High(8.dp, 0.12f, 3.dp, 36.dp, 0.20f, 12.dp),
}

/**
 * A soft shadow that falls a little below the element, instead of the tight elevation shadow:
 * light from above, no hard edge. Put it before any clip, since it draws outside.
 */
fun Modifier.softShadow(shape: Shape, lift: Lift = Lift.High): Modifier = dropShadow(
    shape,
    Shadow(
        radius = lift.farRadius,
        color = Color.Black.copy(alpha = lift.farAlpha),
        offset = DpOffset(0.dp, lift.farDrop),
    ),
).dropShadow(
    shape,
    Shadow(
        radius = lift.nearRadius,
        color = Color.Black.copy(alpha = lift.nearAlpha),
        offset = DpOffset(0.dp, lift.nearDrop),
    ),
)
