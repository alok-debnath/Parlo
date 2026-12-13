package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics

/**
 * A card of options drawn as small pictures side by side, each with a label and a radio under it.
 * Used for settings that are best chosen by looking, such as the call display or background.
 *
 * Up to three options share the card's width; more scroll sideways, each at [optionWidth].
 * [illustration] draws one option inside a frame that is phone-shaped unless [previewShape] and
 * [previewAspectRatio] say otherwise (the app icon picker uses a squircle). [footnote] is a quiet note under the card.
 */
@Composable
fun <T> IllustratedChoice(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    description: String? = null,
    footnote: String? = null,
    optionWidth: Dp = 84.dp,
    previewShape: Shape = PHONE_SHAPE,
    previewAspectRatio: Float = PHONE_ASPECT,
    /** Drawn over the frame without its clip, so it can overhang the edge (a badge, say). */
    overlay: @Composable BoxScope.(T) -> Unit = {},
    illustration: @Composable (T) -> Unit,
) {
    val scrolls = options.size > 3
    val scroll = rememberScrollState()
    // Open with the chosen option in view, gliding to it.
    val optionStep = with(LocalDensity.current) { (optionWidth + 8.dp).roundToPx() }
    LaunchedEffect(scrolls) {
        if (scrolls) {
            val index = options.indexOf(selected).coerceAtLeast(0)
            scroll.animateScrollTo(((index - 1) * optionStep).coerceAtLeast(0))
        }
    }
    Column(modifier.fillMaxWidth()) {
        if (description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = CARD_MARGIN + ROW_PADDING, vertical = 8.dp),
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = CARD_MARGIN),
            shape = RoundedCornerShape(CARD_RADIUS),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Row(
                modifier = Modifier
                    .selectableGroup()
                    .then(if (scrolls) Modifier.horizontalScroll(scroll) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEach { option ->
                    ChoiceOption(
                        label = label(option),
                        selected = option == selected,
                        onSelect = { onSelect(option) },
                        modifier = if (scrolls) Modifier.width(optionWidth) else Modifier.weight(1f),
                        previewShape = previewShape,
                        previewAspectRatio = previewAspectRatio,
                        overlay = { overlay(option) },
                        illustration = { illustration(option) },
                    )
                }
            }
        }
        if (footnote != null) {
            Text(
                text = footnote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = CARD_MARGIN + ROW_PADDING, vertical = 8.dp),
            )
        }
    }
}

private val PHONE_SHAPE = RoundedCornerShape(16.dp)
private const val PHONE_ASPECT = 9f / 18.5f

@Composable
private fun ChoiceOption(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier,
    previewShape: Shape,
    previewAspectRatio: Float,
    overlay: @Composable BoxScope.() -> Unit,
    illustration: @Composable () -> Unit,
) {
    val haptics = rememberHaptics()
    val accent = MaterialTheme.colorScheme.primary
    val frameColor by animateColorAsState(
        if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
        ParloMotion.standard(),
        label = "frame",
    )
    val labelColor by animateColorAsState(
        if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        ParloMotion.standard(),
        label = "label",
    )
    // Same size either way, so an unpicked option never looks disabled; only its frame changes.
    val scale by animateFloatAsState(if (selected) 1f else 0.985f, ParloMotion.bouncy(), label = "scale")
    val frameShape = previewShape
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (!selected) haptics.tick()
                onSelect()
            }
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The frame takes 62% of the option's width but never more than 76dp, so two options
        // don't draw giant phones around small contents. The cap must apply before the frame
        // fills its share, or the fill wins.
        Box(Modifier.fillMaxWidth(0.62f), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    // The frame's shape and proportions come from the caller; by default a slim phone.
                    .widthIn(max = 76.dp)
                    .fillMaxWidth()
                    .aspectRatio(previewAspectRatio)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(frameShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .border(BorderStroke(if (selected) 2.dp else 1.dp, frameColor), frameShape),
                ) {
                    illustration()
                }
                overlay()
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = labelColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = accent),
        )
    }
}
