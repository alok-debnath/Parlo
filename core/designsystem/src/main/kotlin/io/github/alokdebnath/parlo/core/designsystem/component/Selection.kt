package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf

/** One action of a [BottomActionBar]: an icon over a short label, as on One UI. */
@Immutable
data class BottomAction(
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
    actions: List<BottomAction>,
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
            // The round check above the rows' checks selects them all; TalkBack hears "Select all".
            val selectAll = stringResource(R.string.core_designsystem_select_all)
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .pressable(onClick = onToggleAll, role = Role.Checkbox, pressedScale = PressScale.Icon)
                    .semantics(mergeDescendants = true) {
                        contentDescription = selectAll
                        toggleableState = ToggleableState(allSelected)
                    },
                contentAlignment = Alignment.Center,
            ) {
                ParloCheck(allSelected, size = 24.dp)
            }
            // Only the count rolls; "selected" stays where it is.
            Box(Modifier.weight(1f).padding(start = 8.dp)) {
                RollingNumberText(shownTitle, style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp))
            }
            ParloButton(
                text = stringResource(R.string.core_designsystem_cancel),
                onClick = onCancel,
                style = ButtonStyle.Text,
            )
        }
    }
    BottomActionBar(visible = visible, actions = actions)
}

/**
 * One UI's bottom bar of actions: a floating pill of icons over labels, within easy reach of the
 * thumb, rising in as [visible] turns on. Lists under it keep room at the bottom (LargeHeaderList's
 * default padding does), and rows dissolve under it through its own soft fade. Place it over the
 * whole screen; a pushed screen has no tab bar under it. With [aboveKeyboard] it rides up on the
 * keyboard, for pages where you type, such as the contact editor.
 */
@Composable
fun BoxScope.BottomActionBar(visible: Boolean, actions: List<BottomAction>, aboveKeyboard: Boolean = false) {
    ReportActionBar(visible)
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
                // Above the keyboard, or the navigation bar, whichever is taller: never both, or a
                // band of the fade's solid end shows between the bar and the keyboard.
                .windowInsetsPadding(
                    if (aboveKeyboard) {
                        WindowInsets.navigationBars.union(
                            WindowInsets.ime,
                        )
                    } else {
                        WindowInsets.navigationBars
                    },
                )
                .padding(top = 32.dp, bottom = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 360.dp)
                    // As wide as the widest action needs, times the count: equal segments, no slack.
                    .width(IntrinsicSize.Max)
                    .softShadow(shape)
                    .clip(shape)
                    // The overlay colour, lifted off the cards by its shadow like a menu. Solid, not
                    // frosted: it lives inside the screen that frosted surfaces blur.
                    .background(MaterialTheme.colorScheme.colorOf(Backdrop.Overlay))
                    .shineEdge(shape)
                    .height(BAR_HEIGHT)
                    .padding(BAR_PADDING),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The actions share the pill edge to edge, so each pressed area is a true segment
                // of it: concentric with the pill's round ends, gently cornered between actions.
                actions.forEachIndexed { index, action ->
                    BottomActionItem(
                        action,
                        segmentShape(index, actions.size, outer = BAR_HEIGHT / 2 - BAR_PADDING),
                        Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomActionItem(action: BottomAction, shape: Shape, modifier: Modifier = Modifier) {
    val target = action.color.takeOrElse { MaterialTheme.colorScheme.onSurface }
        .let { if (action.enabled) it else it.copy(alpha = ParloAlpha.disabled) }
    // Enabling and disabling fades; a new label ("Save" to "Saving…") cross-fades in place.
    val color by animateColorAsState(target, ParloMotion.standard(), label = "action colour")
    Column(
        modifier
            .fillMaxHeight()
            .clip(shape)
            .pressable(
                onClick = action.onClick,
                enabled = action.enabled,
                pressedScale = PressScale.Icon,
                highlight = true,
            )
            .padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(action.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        AnimatedContent(
            targetState = action.label,
            transitionSpec = { fadeIn(ParloMotion.standard()).togetherWith(fadeOut(ParloMotion.standard())) },
            contentAlignment = Alignment.Center,
            label = "action label",
        ) { label ->
            Text(
                label,
                color = color,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val BAR_HEIGHT = 64.dp
private val BAR_PADDING = 6.dp
