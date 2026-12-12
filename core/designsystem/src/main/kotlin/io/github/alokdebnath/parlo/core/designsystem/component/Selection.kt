package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable

/** One action of a [SelectionBars] bottom pill. */
@Immutable
data class SelectionAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val color: Color = Color.Unspecified,
)

/**
 * One UI's selection mode: a bar slides down over the header with "All" and the count, and a
 * floating pill of actions rises in place of the tab bar (which hides while this shows). Place it
 * over the whole screen.
 */
@Composable
fun BoxScope.SelectionBars(
    visible: Boolean,
    title: String,
    allSelected: Boolean,
    onToggleAll: () -> Unit,
    onCancel: () -> Unit,
    actions: List<SelectionAction>,
) {
    HideTabBar(visible)
    // The count as it was while selecting, so the bar doesn't flash "0 selected" as it leaves.
    val lastTitle = remember { arrayOf(title) }
    if (visible) lastTitle[0] = title
    val shownTitle = if (visible) title else lastTitle[0]
    // Back leaves selection first, never the screen.
    BackHandler(enabled = visible, onBack = onCancel)
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.TopCenter),
        enter = slideInVertically(ParloMotion.standard()) { -it } + fadeIn(ParloMotion.standard()),
        exit = slideOutVertically(ParloMotion.standard()) { -it } + fadeOut(ParloMotion.standard()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // "All" sits under its box, as on One UI.
            Column(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .pressable(onClick = onToggleAll, role = Role.Checkbox, pressedScale = PressScale.Tile)
                    // One TalkBack item: "All, checkbox, checked".
                    .semantics(mergeDescendants = true) {
                        toggleableState = ToggleableState(allSelected)
                    }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Checkbox(
                    checked = allSelected,
                    onCheckedChange = null,
                    modifier = Modifier.size(28.dp).clearAndSetSemantics {},
                )
                Text(
                    stringResource(R.string.core_designsystem_select_all),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedContent(
                targetState = shownTitle,
                transitionSpec = {
                    (slideInVertically(ParloMotion.standard()) { it / 2 } + fadeIn(ParloMotion.standard()))
                        .togetherWith(slideOutVertically(ParloMotion.standard()) { -it / 2 } + fadeOut())
                },
                modifier = Modifier.weight(1f).padding(start = 8.dp),
                label = "selection count",
            ) { text ->
                Text(text, style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp))
            }
            ParloButton(
                text = stringResource(R.string.core_designsystem_cancel),
                onClick = onCancel,
                style = ButtonStyle.Text,
            )
        }
    }
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(ParloMotion.standard()) { it } + fadeIn(ParloMotion.standard()),
        exit = slideOutVertically(ParloMotion.standard()) { it } + fadeOut(ParloMotion.standard()),
    ) {
        val shape = RoundedCornerShape(32.dp)
        val page = MaterialTheme.colorScheme.background
        // Its own soft fade, so rows dissolve under the pill instead of showing through it.
        Box(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(0f to page.copy(alpha = 0f), 0.4f to page.copy(alpha = 0.92f), 1f to page),
                )
                .navigationBarsPadding()
                .padding(top = 32.dp, bottom = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 360.dp)
                    .softShadow(shape)
                    .clip(shape)
                    // A step lighter than the cards, so it reads as floating over them.
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .height(64.dp)
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions.forEach { action -> SelectionActionItem(action) }
            }
        }
    }
}

@Composable
private fun SelectionActionItem(action: SelectionAction) {
    val color = action.color.takeOrElse { MaterialTheme.colorScheme.onSurface }
        .let { if (action.enabled) it else it.copy(alpha = ParloAlpha.disabled) }
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .pressable(
                onClick = action.onClick,
                enabled = action.enabled,
                pressedScale = PressScale.Icon,
                highlight = true,
            )
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(action.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(
            action.label,
            color = color,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
