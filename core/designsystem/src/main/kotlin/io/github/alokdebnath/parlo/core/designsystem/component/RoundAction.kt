package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn

/**
 * A round button with a label under it, as on the call screen. [checked] inverts the colours,
 * for toggles such as mute and speaker. [shape] makes it a squircle. Its fill is the raised
 * colour for [backdrop], unless [containerColor] says otherwise.
 */
@Composable
fun RoundAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    checked: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 68.dp,
    backdrop: Backdrop = Backdrop.Page,
    containerColor: Color? = null,
    contentColor: Color? = null,
    showLabel: Boolean = true,
    stateDescription: String? = null,
    shape: Shape = CircleShape,
    /** False when the caller plays its own haptic (a toggle's on/off, hang up's reject). */
    haptic: Boolean = true,
    /** Extra drawing for the circle itself, applied inside its clip and under its colour: frosted glass, a rim. */
    circleModifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        containerColor ?: if (checked) colors.onSurface else colors.raisedOn(backdrop),
        ParloMotion.standard(),
        label = "container",
    )
    val content by animateColorAsState(
        contentColor ?: if (checked) colors.surface else colors.onSurface,
        ParloMotion.standard(),
        label = "content",
    )
    // The whole button, label included, is one touch target and one TalkBack item.
    Column(
        modifier = modifier
            .pressable(
                onClick = onClick,
                enabled = enabled,
                pressedScale = PressScale.Tile,
                role = null,
                haptic = haptic,
            )
            .semantics(mergeDescendants = true) {
                role = if (stateDescription != null) Role.Switch else Role.Button
                stateDescription?.let { this.stateDescription = it }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .then(circleModifier)
                // Scale the colour's own alpha: copy(alpha = 0.4f) would turn a transparent fill black.
                .background(if (enabled) container else container.copy(alpha = container.alpha * 0.4f)),
            contentAlignment = Alignment.Center,
        ) {
            // A button that changes its icon (play and pause, a keypad that becomes a cross) morphs.
            Crossfade(icon, animationSpec = ParloMotion.standard(), label = "icon") { shown ->
                Icon(
                    shown,
                    contentDescription = if (showLabel) null else label,
                    tint = if (enabled) content else content.copy(alpha = content.alpha * 0.4f),
                    modifier = Modifier.size(size * 0.38f),
                )
            }
        }
        if (showLabel) {
            // Centred while the two cross: a Crossfade pins both to the start, so a shorter
            // label (Keypad to Hide) would sit to the left until the longer one had gone.
            AnimatedContent(
                targetState = label,
                contentAlignment = Alignment.TopCenter,
                transitionSpec = {
                    fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) using null
                },
                label = "label",
            ) { shown ->
                Text(
                    text = shown,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
