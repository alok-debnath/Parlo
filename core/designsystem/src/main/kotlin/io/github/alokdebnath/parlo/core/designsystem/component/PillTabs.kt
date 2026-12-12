package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import kotlinx.coroutines.launch

/**
 * Text tabs for switching between views of one list. The chosen label sits in a tinted capsule
 * that glides and resizes to the next label; nothing else is drawn, so the row stays light.
 *
 * The capsule is drawn in the draw phase, so its animation never recomposes the row, and every
 * label keeps one weight so tab widths don't shift under the moving capsule.
 */
@Composable
fun PillTabs(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val scroll = rememberScrollState()
    val haptics = rememberHaptics()
    val bounds = remember(options.size) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val x = remember { Animatable(0f) }
    val w = remember { Animatable(0f) }
    val target = bounds[selected]
    val tint = MaterialTheme.colorScheme.primaryContainer

    LaunchedEffect(target) {
        val (left, width) = target ?: return@LaunchedEffect
        // Keep the chosen tab in view when the row scrolls.
        val visibleStart = scroll.value.toFloat()
        val visibleEnd = visibleStart + scroll.viewportSize
        if (left < visibleStart || left + width > visibleEnd) {
            launch { scroll.animateScrollTo((left - 48f).toInt().coerceAtLeast(0)) }
        }
        if (w.value == 0f) {
            x.snapTo(left)
            w.snapTo(width)
        } else {
            launch { x.animateTo(left, ParloMotion.standard()) }
            w.animateTo(width, ParloMotion.standard())
        }
    }

    // Scrolls sideways when the labels don't fit; the capsule scrolls with them.
    Row(
        modifier = modifier
            .horizontalScroll(scroll)
            .padding(contentPadding)
            .height(48.dp)
            .selectableGroup()
            .drawBehind {
                if (w.value > 0f) {
                    val pill = 36.dp.toPx()
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(x.value, (size.height - pill) / 2),
                        size = Size(w.value, pill),
                        cornerRadius = CornerRadius(pill / 2),
                    )
                }
            },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, label ->
            val isSelected = index == selected
            val color by animateColorAsState(
                if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                ParloMotion.standard(),
                label = "tab",
            )
            val press = remember { Animatable(1f) }
            val scope = rememberCoroutineScope()
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .onPlaced { bounds[index] = it.positionInParent().x to it.size.width.toFloat() }
                    .clip(RoundedCornerShape(50))
                    .selectable(selected = isSelected, role = Role.Tab) {
                        if (!isSelected) {
                            haptics.tick()
                            scope.launch {
                                press.snapTo(0.94f)
                                press.animateTo(1f, ParloMotion.press())
                            }
                            onSelect(index)
                        }
                    }
                    .graphicsLayer {
                        scaleX = press.value
                        scaleY = press.value
                    }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = color,
                    maxLines = 1,
                )
            }
        }
    }
}
