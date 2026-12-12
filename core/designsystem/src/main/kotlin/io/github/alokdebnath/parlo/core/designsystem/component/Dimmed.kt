package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion

/** Shared opacities. */
@Suppress("ktlint:standard:property-naming")
object ParloAlpha {
    /** Content that cannot be used right now. */
    const val disabled = 0.38f

    /** A whole row that is unavailable: lighter than enabled, but its hint stays readable. */
    const val dimmedRow = 0.5f
}

/** Fades a row to the unavailable look and tells TalkBack it is disabled. */
@Composable
fun Modifier.dimmed(disabled: Boolean, alpha: Float = ParloAlpha.dimmedRow): Modifier {
    val shown by animateFloatAsState(if (disabled) alpha else 1f, ParloMotion.standard(), label = "dim")
    return graphicsLayer { this.alpha = shown }.then(if (disabled) Modifier.semantics { disabled() } else Modifier)
}
