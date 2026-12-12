package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import kotlin.math.roundToInt

/** A settings row with a switch; the whole row toggles it, as on One UI. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressTint(interaction, enabled)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interaction,
                indication = null,
            ) {
                haptics.toggle(it)
                onCheckedChange(it)
            }
            .heightIn(min = 64.dp)
            .padding(horizontal = ROW_PADDING, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                title,
                style = ParloThemeExtras.typography.listTitle,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = ParloThemeExtras.typography.listCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** One option in a single-choice list. */
@Composable
fun RadioRow(
    title: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressTint(interaction)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = interaction,
                indication = null,
            ) {
                if (!selected) haptics.tick()
                onSelect()
            }
            .heightIn(min = 56.dp)
            .padding(start = ROW_PADDING - 4.dp, end = ROW_PADDING, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                title,
                style = ParloThemeExtras.typography.listTitle,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = ParloThemeExtras.typography.listCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** One option in a multiple-choice list: the whole row ticks its box. */
@Composable
fun CheckRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressTint(interaction, enabled)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = interaction,
                indication = null,
            ) {
                haptics.toggle(it)
                onCheckedChange(it)
            }
            .heightIn(min = 56.dp)
            .padding(start = ROW_PADDING - 4.dp, end = ROW_PADDING, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        if (leading != null) {
            Box(Modifier.padding(start = 8.dp)) { leading() }
        }
        Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = ParloThemeExtras.typography.listTitle)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = ParloThemeExtras.typography.listCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * A settings row with a slider: the title on the left, the current value in the accent colour on
 * the right. It ticks at every step and saves once, when the finger lifts, so dragging never
 * writes settings on every frame.
 */
@Composable
fun SliderRow(
    title: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    valueText: (Int) -> String,
    modifier: Modifier = Modifier,
    step: Int = 1,
    enabled: Boolean = true,
) {
    val haptics = rememberHaptics()
    val steps = ((range.last - range.first) / step - 1).coerceAtLeast(0)
    var dragging by remember { mutableFloatStateOf(value.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    // Follow the saved value, but never while a finger is moving the slider.
    // Also re-sync when the finger lifts, in case the save was clamped or didn't take.
    LaunchedEffect(value, isDragging) { if (!isDragging) dragging = value.toFloat() }
    val shown = valueText(dragging.roundToInt())
    Column(modifier.fillMaxWidth().padding(horizontal = ROW_PADDING, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = ParloThemeExtras.typography.listTitle, modifier = Modifier.weight(1f))
            AnimatedContent(
                targetState = shown,
                transitionSpec = {
                    (slideInVertically(ParloMotion.standard()) { it / 2 } + fadeIn(ParloMotion.standard()))
                        .togetherWith(slideOutVertically(ParloMotion.standard()) { -it / 2 } + fadeOut())
                },
                label = "slider value",
            ) { text ->
                Text(text, style = ParloThemeExtras.typography.listCaption, color = MaterialTheme.colorScheme.primary)
            }
        }
        Slider(
            value = dragging,
            onValueChange = {
                isDragging = true
                if (it.roundToInt() != dragging.roundToInt()) haptics.tick()
                dragging = it
            },
            onValueChangeFinished = {
                isDragging = false
                onChange(dragging.roundToInt())
            },
            enabled = enabled,
            modifier = Modifier.semantics { stateDescription = shown },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = steps,
        )
    }
}
