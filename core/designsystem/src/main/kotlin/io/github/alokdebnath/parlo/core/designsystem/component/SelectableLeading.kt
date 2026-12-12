package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion

/**
 * The leading slot of a selectable row: [content] (an avatar, a call-type glyph) that gives way to a checkbox,
 * with a fade and a small scale, while the list is in selection mode. It keeps a fixed [size], so the row's text
 * does not move. The checkbox only shows the state; the row itself handles the tap.
 */
@Composable
fun SelectableLeading(
    selecting: Boolean,
    selected: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedContent(
        targetState = selecting,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard(), initialScale = 0.8f))
                .togetherWith(fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.8f))
        },
        label = "selectable leading",
    ) { choosing ->
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            if (choosing) Checkbox(checked = selected, onCheckedChange = null) else content()
        }
    }
}
