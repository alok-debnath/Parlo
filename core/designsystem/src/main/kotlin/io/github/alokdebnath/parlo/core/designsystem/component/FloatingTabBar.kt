package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics

/** One tab of a [FloatingTabBar]. */
data class TabItem(val icon: ImageVector, val label: String)

/**
 * A floating bar of a few tabs. The selected tab sits in a pill that glides to the next tab with
 * a spring when the selection changes, with a light haptic tick.
 */
@Composable
fun FloatingTabBar(items: List<TabItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(32.dp)
    Box(modifier.navigationBarsPadding().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier
                .widthIn(max = 360.dp)
                .padding(horizontal = 24.dp)
                .shadow(6.dp, shape, ambientColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.12f))
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .height(64.dp)
                .padding(6.dp),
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
                    .clip(RoundedCornerShape(26.dp))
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
                            .clip(RoundedCornerShape(26.dp))
                            .pressable(
                                onClick = {
                                    if (!isSelected) {
                                        haptics.tick()
                                        onSelect(index)
                                    }
                                },
                                role = Role.Tab,
                                pressedScale = 0.94f,
                                haptic = false,
                            )
                            .semantics { this.selected = isSelected },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            color = tint,
                        )
                    }
                }
            }
        }
    }
}
