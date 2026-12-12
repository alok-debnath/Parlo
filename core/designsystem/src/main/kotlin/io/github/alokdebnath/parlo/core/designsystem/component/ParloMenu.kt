package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics

/** One entry of a [ParloMenu]. */
data class MenuEntry(
    val label: String,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    /** For a menu of choices: true marks the current one with a tick; null for plain actions. */
    val selected: Boolean? = null,
    val onClick: () -> Unit,
)

/**
 * One UI's pop-up menu: a single rounded card of text rows that opens from the button that
 * shows it, its top corner over the button, and grows out of that corner.
 *
 * Place it in the same box as its button; it positions itself over that box. [containerColor]
 * must be opaque; it defaults to the theme's raised surface.
 */
@Composable
fun ParloMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    entries: List<MenuEntry>,
    containerColor: Color = Color.Unspecified,
) {
    val visible = remember { MutableTransitionState(false) }
    LaunchedEffect(expanded) { visible.targetState = expanded }
    if (visible.currentState || visible.targetState) {
        MenuPopup(
            visible,
            onDismiss,
            entries,
            containerColor.takeOrElse {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        )
    }
}

/** Room around the card inside the popup window, so its shadow isn't cut off. */
private val ShadowMargin = 24.dp

@Composable
private fun MenuPopup(
    visible: MutableTransitionState<Boolean>,
    onDismiss: () -> Unit,
    entries: List<MenuEntry>,
    containerColor: Color,
) {
    val density = LocalDensity.current
    val inset = with(density) { 4.dp.roundToPx() }
    val margin = with(density) { ShadowMargin.roundToPx() }
    val shape = RoundedCornerShape(18.dp)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val origin = TransformOrigin(if (rtl) 0f else 1f, 0f)
    val maxHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } - 96.dp
    val title = stringResource(R.string.core_designsystem_menu)
    // One pick per opening: a second tap in the same frame, or during the close, does nothing.
    var picked by remember { mutableStateOf(false) }
    Popup(
        popupPositionProvider = remember(inset, margin) { OverAnchorPosition(inset, margin) },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        AnimatedVisibility(
            visibleState = visible,
            modifier = Modifier.padding(ShadowMargin),
            enter = scaleIn(ParloMotion.standard(), initialScale = 0.6f, transformOrigin = origin) +
                fadeIn(ParloMotion.standard()),
            exit = scaleOut(ParloMotion.standard(), targetScale = 0.8f, transformOrigin = origin) +
                fadeOut(ParloMotion.standard()),
        ) {
            Column(
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .widthIn(min = 148.dp, max = 260.dp)
                    .heightIn(max = maxHeight)
                    .softShadow(shape, Lift.Low)
                    .clip(shape)
                    .background(containerColor)
                    .semantics { paneTitle = title }
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
            ) {
                entries.forEach { entry ->
                    MenuRow(
                        entry = entry,
                        onClick = {
                            // Ignore a second tap while the menu is closing.
                            if (!picked && visible.targetState) {
                                picked = true
                                onDismiss()
                                entry.onClick()
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuRow(entry: MenuEntry, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val textColor by animateColorAsState(
        when {
            !entry.enabled -> colors.onSurface.copy(alpha = 0.38f)
            entry.destructive -> colors.error
            entry.selected == true -> colors.primary
            else -> colors.onSurface
        },
        ParloMotion.standard(),
        label = "menu text",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .pressable(
                onClick = onClick,
                enabled = entry.enabled,
                role = if (entry.selected != null) Role.RadioButton else Role.Button,
                pressedScale = 0.98f,
                highlight = true,
            )
            .then(if (entry.selected != null) Modifier.semantics { selected = entry.selected } else Modifier)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = entry.label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 20.sp),
            color = textColor,
            modifier = Modifier.weight(1f),
        )
        AnimatedVisibility(
            visible = entry.selected == true,
            enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy()),
            exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard()),
        ) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.padding(start = 12.dp).size(18.dp),
            )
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
    menuColor: Color = Color.Unspecified,
) {
    var open by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val iconTint by animateColorAsState(
        tint.takeOrElse { LocalContentColor.current },
        ParloMotion.standard(),
        label = "menu button tint",
    )
    Box {
        IconButton(
            onClick = {
                haptics.tap()
                open = true
            },
        ) {
            Icon(icon, contentDescription = contentDescription, tint = iconTint)
        }
        ParloMenu(expanded = open, onDismiss = { open = false }, entries = entries, containerColor = menuColor)
    }
}

/**
 * Puts the card's top end corner on the anchor's top end corner (a little inside it), so the
 * menu covers its button; keeps it on screen. The popup is [margin] larger than the card on each
 * side, for its shadow.
 */
private class OverAnchorPosition(private val inset: Int, private val margin: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.right - popupContentSize.width - inset + margin
        } else {
            anchorBounds.left + inset - margin
        }
        val y = anchorBounds.top + inset - margin
        return IntOffset(
            x.coerceIn(-margin, (windowSize.width - popupContentSize.width + margin).coerceAtLeast(-margin)),
            y.coerceIn(-margin, (windowSize.height - popupContentSize.height + margin).coerceAtLeast(-margin)),
        )
    }
}
