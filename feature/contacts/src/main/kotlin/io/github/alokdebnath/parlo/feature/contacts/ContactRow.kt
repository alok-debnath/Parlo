package io.github.alokdebnath.parlo.feature.contacts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.SharedKeys
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.sharedTextAcrossScreens
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.ContactSummary

/** Space from the card edge to the name: inset, 40dp avatar, gap. Dividers start here. */
internal val ContactNameStart = ParloSpacing.rowInset + 40.dp + 16.dp

@Composable
internal fun ContactRow(
    contact: ContactSummary,
    displayName: String,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    /** False where the same contact shows twice on screen (Frequently contacted), to keep one flying picture. */
    sharedAvatar: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressable(
                onClick = onClick,
                onLongClick = onLongClick,
                pressedScale = 1f,
                highlight = true,
                role = if (selecting) Role.Checkbox else Role.Button,
            )
            .semantics { if (selecting) toggleableState = ToggleableState(selected) }
            .heightIn(min = 64.dp)
            .padding(horizontal = ParloSpacing.rowInset, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AnimatedContent(
            targetState = selecting,
            transitionSpec = {
                (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard(), initialScale = 0.6f))
                    .togetherWith(
                        fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.6f),
                    )
                    .using(SizeTransform(clip = false))
            },
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(40.dp),
            label = "avatar or checkbox",
        ) { picking ->
            if (picking) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Checkbox(checked = selected, onCheckedChange = null)
                }
            } else {
                Avatar(
                    name = displayName,
                    photoUri = contact.photoUri,
                    size = 40.dp,
                    // Grows into the details' large picture when the contact opens.
                    modifier = if (sharedAvatar) {
                        Modifier.sharedTextAcrossScreens(SharedKeys.avatar("contact-${contact.id}"))
                    } else {
                        Modifier
                    },
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
