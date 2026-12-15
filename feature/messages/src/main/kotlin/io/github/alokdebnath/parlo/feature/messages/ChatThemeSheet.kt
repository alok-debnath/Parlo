package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ParloSheet
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable

/** The chat themes as round swatches; [selected] is the conversation's stored theme, [onPick] gets the new one (null: default). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatThemeSheet(selected: Int?, onPick: (Int?) -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val choices = buildList {
        add(
            Triple<Int?, Int, BubbleColors>(
                null,
                R.string.feature_messages_theme_default,
                BubbleColors(scheme.primary, scheme.onPrimary),
            ),
        )
        ChatThemes.all.forEachIndexed { index, theme -> add(Triple(index + 1, theme.nameRes, theme.colors(dark))) }
    }
    ParloSheet(onDismiss = onDismiss) { close ->
        Text(
            stringResource(R.string.feature_messages_chat_theme),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            maxItemsInEachRow = SWATCHES_PER_ROW,
        ) {
            choices.forEach { (index, name, colors) ->
                Swatch(
                    name = stringResource(name),
                    colors = colors,
                    selected = index == selected,
                    onClick = { close { onPick(index) } },
                )
            }
        }
    }
}

@Composable
private fun Swatch(name: String, colors: BubbleColors, selected: Boolean, onClick: () -> Unit) {
    val ring by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
        ParloMotion.standard(),
        label = "swatch ring",
    )
    Column(
        Modifier
            .width(SWATCH_CELL)
            .clip(MaterialTheme.shapes.medium)
            .pressable(onClick = onClick, role = Role.RadioButton, pressedScale = PressScale.Button)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(SWATCH_SIZE + 12.dp).border(2.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(SWATCH_SIZE).clip(CircleShape).background(colors.bubble),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = selected,
                    enter = scaleIn(ParloMotion.bouncy()) + fadeIn(ParloMotion.standard()),
                    exit = scaleOut(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
                ) {
                    Icon(
                        ParloIcons.Check,
                        contentDescription = null,
                        tint = colors.onBubble,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

private const val SWATCHES_PER_ROW = 4
private val SWATCH_CELL = 72.dp
private val SWATCH_SIZE = 48.dp
