package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.SwipeAction
import io.github.alokdebnath.parlo.core.designsystem.component.SwipeActionsRow
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRed
import io.github.alokdebnath.parlo.core.model.CallLogGroup
import io.github.alokdebnath.parlo.core.model.isMissedKind

/**
 * One line of Recents: tap to expand with Call, Message and Details; swipe right to call and
 * left to message; long-press to start selecting.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RecentRow(
    group: CallLogGroup,
    name: String?,
    expanded: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCall: () -> Unit,
    onMessage: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val call = group.latest
    val hasNumber = call.number.isNotEmpty()
    val title = call.displayName(name)
    val missed = call.type.isMissedKind

    SwipeActionsRow(
        startAction = SwipeAction(Icons.Filled.Call, stringResource(R.string.feature_recents_call), ParloGreen, onCall)
            .takeIf { hasNumber },
        endAction = SwipeAction(
            Icons.AutoMirrored.Filled.Message,
            stringResource(R.string.feature_recents_message),
            MaterialTheme.colorScheme.primary,
            onMessage,
        ).takeIf { hasNumber },
        enabled = !selecting,
        modifier = modifier,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    role = if (selecting) Role.Checkbox else Role.Button,
                ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (selecting) {
                    Checkbox(checked = selected, onCheckedChange = null)
                } else {
                    Avatar(name = name ?: call.cachedName, photoUri = call.cachedPhotoUri, size = 44.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (group.count > 1) "$title (${group.count})" else title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (missed) ParloRed else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            call.type.icon,
                            contentDescription = call.type.label(),
                            modifier = Modifier.size(14.dp),
                            tint = if (missed) ParloRed else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val detail = listOfNotNull(
                            call.account?.label,
                            if (name != null ||
                                call.cachedName != null
                            ) {
                                call.cachedNumberLabel ?: call.number
                            } else {
                                call.location
                            },
                        ).joinToString("  ")
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = timeOfDay(call.dateMillis),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(visible = expanded && !selecting) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 74.dp, end = 16.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (hasNumber) {
                        ExpandedAction(Icons.Filled.Call, stringResource(R.string.feature_recents_call), onCall)
                        ExpandedAction(
                            Icons.AutoMirrored.Filled.Message,
                            stringResource(R.string.feature_recents_message),
                            onMessage,
                        )
                    }
                    ExpandedAction(Icons.Filled.Info, stringResource(R.string.feature_recents_details), onDetails)
                }
            }
        }
    }
}

@Composable
private fun ExpandedAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    androidx.compose.material3.FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(icon, contentDescription = label)
    }
}
