package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** How far something floats: how wide, dark and low its shadow falls. */
enum class Lift(val radius: Dp, val alpha: Float, val drop: Dp) {
    /** Menus and pop-ups close to the content. */
    Low(radius = 20.dp, alpha = 0.16f, drop = 6.dp),

    /** Bars and cards floating over the page. */
    High(radius = 32.dp, alpha = 0.22f, drop = 10.dp),
}

/**
 * A soft, wide shadow that falls a little below the element, instead of the tight elevation
 * shadow: light from above, no hard edge. Put it before any clip, since it draws outside.
 */
fun Modifier.softShadow(shape: Shape, lift: Lift = Lift.High): Modifier = dropShadow(
    shape,
    Shadow(
        radius = lift.radius,
        color = Color.Black.copy(alpha = lift.alpha),
        offset = DpOffset(0.dp, lift.drop),
    ),
)
