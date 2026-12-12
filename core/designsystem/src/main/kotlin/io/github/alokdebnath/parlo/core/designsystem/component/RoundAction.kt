package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A round button with a label under it, as on the call screen. [checked] inverts the colours,
 * for toggles such as mute and speaker.
 */
@Composable
fun RoundAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    checked: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 68.dp,
    containerColor: Color? = null,
    contentColor: Color? = null,
    showLabel: Boolean = true,
    stateDescription: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val container = containerColor ?: if (checked) colors.onSurface else colors.surfaceContainerHigh
    val content = contentColor ?: if (checked) colors.surface else colors.onSurface
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = if (enabled) container else container.copy(alpha = 0.4f),
            contentColor = if (enabled) content else content.copy(alpha = 0.4f),
            modifier = Modifier
                .size(size)
                .semantics {
                    role = if (stateDescription != null) Role.Switch else Role.Button
                    stateDescription?.let { this.stateDescription = it }
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = if (showLabel) null else label, modifier = Modifier.size(size * 0.38f))
            }
        }
        if (showLabel) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
            )
        }
    }
}
