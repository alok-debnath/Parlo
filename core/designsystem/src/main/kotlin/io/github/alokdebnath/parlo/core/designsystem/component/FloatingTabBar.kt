package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics

/**
 * One tab of a [FloatingTabBar]: its outline icon, the filled one it turns into when selected, and
 * its name. [badge] counts what waits there (unread conversations), 0 for none; [badgeLabel] says it for TalkBack.
 */
data class TabItem(
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val label: String,
    val badge: Int = 0,
    val badgeLabel: String? = null,
)

/**
 * A small floating bar of icon tabs (labels go to TalkBack). The selected tab sits in a pill that glides to the next tab with
 * a spring when the selection changes, with a light haptic tick.
 */
@Composable
fun FloatingTabBar(items: List<TabItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(32.dp)
    Box(modifier.navigationBarsPadding().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier
                .widthIn(max = TAB_WIDTH * items.size + BAR_MARGIN * 2)
                .padding(horizontal = BAR_MARGIN)
                .softShadow(shape)
                .clip(shape)
                // Frosted like the menus: the list behind shows through, blurred.
                .then(rememberFrostedSurface(MaterialTheme.colorScheme.surfaceContainer, FrostedSurface.Bar))
                .shineEdge(shape)
                .height(56.dp)
                .padding(5.dp),
        ) {
            val tabWidth = maxWidth / items.size
            val pillOffset by animateDpAsState(tabWidth * selected, ParloMotion.bouncy(), label = "pill")
            Box(
                Modifier
                    .offset {
                        // Springy, but never past the bar's ends, where it would be cut off.
                        val max = (maxWidth - tabWidth).roundToPx()
                        IntOffset(pillOffset.roundToPx().coerceIn(0, max), 0)
                    }
                    .width(tabWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(23.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            )
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly) {
                items.forEachIndexed { index, item ->
                    val isSelected = index == selected
                    val tint by animateColorAsState(
                        if (isSelected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        ParloMotion.standard(),
                        label = "tint",
                    )
                    Column(
                        modifier = Modifier
                            .width(tabWidth)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(23.dp))
                            .pressable(
                                onClick = {
                                    if (!isSelected) {
                                        haptics.tick()
                                        onSelect(index)
                                    }
                                },
                                role = Role.Tab,
                                pressedScale = PressScale.Button,
                                haptic = false,
                            )
                            .semantics {
                                this.selected = isSelected
                                contentDescription =
                                    listOfNotNull(item.label, item.badgeLabel?.takeIf { item.badge > 0 })
                                        .joinToString(", ")
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        // The outline fills in as the tab is selected, and empties as it is left. A tab
                        // with one icon for both states has nothing to fade.
                        val fades = item.selectedIcon !== item.icon
                        Box {
                            Crossfade(
                                isSelected && fades,
                                animationSpec = tween(TAB_ICON_FADE_MILLIS),
                                label = "tabIcon",
                            ) { on ->
                                Icon(
                                    if (on) item.selectedIcon else item.icon,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            TabBadge(item.badge, Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp))
                        }
                    }
                }
            }
        }
    }
}

/** A small count on a tab's corner, growing in when something arrives and shrinking away when read. */
@Composable
private fun TabBadge(count: Int, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = count > 0,
        modifier = modifier,
        enter = scaleIn(ParloMotion.bouncy()) + fadeIn(ParloMotion.standard()),
        exit = scaleOut(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
    ) {
        // The last count stays drawn while the badge shrinks away.
        var shown by remember { mutableIntStateOf(count) }
        if (count > 0) shown = count
        Box(
            Modifier
                .heightIn(min = 16.dp)
                .widthIn(min = 16.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (shown > MAX_BADGE) "$MAX_BADGE+" else shown.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

private val TAB_WIDTH = 60.dp
private val BAR_MARGIN = 24.dp
private const val TAB_ICON_FADE_MILLIS = 160
private const val MAX_BADGE = 99
