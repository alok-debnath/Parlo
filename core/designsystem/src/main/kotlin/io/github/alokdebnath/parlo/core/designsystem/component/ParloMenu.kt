package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable

/** One entry of a [ParloMenu]. */
data class MenuEntry(
    val label: String,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    /** For a menu of choices: the current one shows a tick. */
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * One UI's pop-up menu: a single rounded card of text rows that opens from the button that
 * shows it, its top corner over the button, and grows out of that corner.
 *
 * Place it in the same box as its button; it positions itself over that box.
 */
@Composable
fun ParloMenu(expanded: Boolean, onDismiss: () -> Unit, entries: List<MenuEntry>) {
    val visible = remember { MutableTransitionState(false) }
    LaunchedEffect(expanded) { visible.targetState = expanded }
    if (!visible.currentState && !visible.targetState) return

    val density = LocalDensity.current
    val inset = with(density) { 4.dp.roundToPx() }
    val shape = RoundedCornerShape(26.dp)
    Popup(
        popupPositionProvider = remember(inset) { OverAnchorPosition(inset) },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        AnimatedVisibility(
            visibleState = visible,
            enter = scaleIn(ParloMotion.standard(), initialScale = 0.6f, transformOrigin = TransformOrigin(1f, 0f)) +
                fadeIn(ParloMotion.standard()),
            exit = scaleOut(ParloMotion.standard(), targetScale = 0.8f, transformOrigin = TransformOrigin(1f, 0f)) +
                fadeOut(ParloMotion.standard()),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 200.dp, max = 300.dp)
                    .shadow(16.dp, shape)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .shineRim(shape, strength = 0.5f)
                    .padding(vertical = 8.dp),
            ) {
                entries.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressable(
                                onClick = {
                                    onDismiss()
                                    entry.onClick()
                                },
                                enabled = entry.enabled,
                                role = Role.Button,
                                pressedScale = 0.98f,
                            )
                            .semantics { selected = entry.selected }
                            .padding(horizontal = 24.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = entry.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = when {
                                !entry.enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                                entry.destructive -> MaterialTheme.colorScheme.error
                                entry.selected -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (entry.selected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 16.dp).size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The ⋮ button (or another [icon]) with its [ParloMenu]. */
@Composable
fun MoreMenuButton(
    contentDescription: String,
    entries: List<MenuEntry>,
    icon: ImageVector = Icons.Filled.MoreVert,
    tint: Color = Color.Unspecified,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(icon, contentDescription = contentDescription, tint = tint.takeOrElse { LocalContentColor.current })
        }
        ParloMenu(expanded = open, onDismiss = { open = false }, entries = entries)
    }
}

/**
 * Puts the menu's top end corner on the anchor's top end corner (a little inside it), so the
 * menu covers its button; keeps it on screen.
 */
private class OverAnchorPosition(private val inset: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.right - popupContentSize.width - inset
        } else {
            anchorBounds.left + inset
        }
        val y = anchorBounds.top + inset
        return IntOffset(
            x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)),
        )
    }
}
