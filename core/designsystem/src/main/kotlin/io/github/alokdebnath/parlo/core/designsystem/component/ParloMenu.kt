package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics

/** One entry of a [ParloMenu]. A null entry in the list draws a divider. */
data class MenuEntry(
    val label: String,
    val icon: ImageVector? = null,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/** A rounded pop-up menu with icons, a haptic on choice, and red text for destructive entries. */
@Composable
fun ParloMenu(expanded: Boolean, onDismiss: () -> Unit, entries: List<MenuEntry?>) {
    val haptics = rememberHaptics()
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 12.dp,
        offset = DpOffset((-8).dp, 0.dp),
        modifier = Modifier.widthIn(min = 220.dp),
    ) {
        entries.forEach { entry ->
            if (entry == null) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                return@forEach
            }
            val color = if (entry.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            DropdownMenuItem(
                text = { Text(entry.label, style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = entry.icon?.let { icon -> { Icon(icon, contentDescription = null) } },
                enabled = entry.enabled,
                colors = MenuDefaults.itemColors(textColor = color, leadingIconColor = color),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                onClick = {
                    haptics.tap()
                    onDismiss()
                    entry.onClick()
                },
            )
        }
    }
}

/** The ⋮ button with its [ParloMenu]. */
@Composable
fun MoreMenuButton(contentDescription: String, entries: List<MenuEntry?>) {
    var open by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    Box {
        IconButton(onClick = {
            haptics.tap()
            open = true
        }) {
            Icon(Icons.Filled.MoreVert, contentDescription = contentDescription)
        }
        ParloMenu(expanded = open, onDismiss = { open = false }, entries = entries)
    }
}
