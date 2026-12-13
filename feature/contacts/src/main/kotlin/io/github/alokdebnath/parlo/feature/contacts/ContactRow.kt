package io.github.alokdebnath.parlo.feature.contacts

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.SelectableLeading
import io.github.alokdebnath.parlo.core.designsystem.component.highlightRanges
import io.github.alokdebnath.parlo.core.designsystem.motion.SharedKeys
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.sharedTextAcrossScreens
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.ContactSummary

/** Space from the card edge to the name: inset, 40dp avatar, gap. Dividers start here. */
private val CONTACT_AVATAR_SIZE = 40.dp
private val CONTACT_ROW_GAP = 16.dp

/** Where a contact's name starts: the divider under a row begins here. */
internal val ContactNameStart = ParloSpacing.rowInset + CONTACT_AVATAR_SIZE + CONTACT_ROW_GAP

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
    /** While searching: the characters of [displayName] and [subtitle] that matched, shown in bold. */
    nameRanges: List<IntRange> = emptyList(),
    subtitleRanges: List<IntRange> = emptyList(),
    /** False where the same contact shows twice on screen (Frequently contacted), to keep one flying picture. */
    sharedAvatar: Boolean = true,
) {
    val highlight = MaterialTheme.colorScheme.primary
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
        horizontalArrangement = Arrangement.spacedBy(CONTACT_ROW_GAP),
    ) {
        SelectableLeading(selecting = selecting, selected = selected, size = CONTACT_AVATAR_SIZE) {
            Avatar(
                name = displayName,
                photoUri = contact.photoUri,
                size = CONTACT_AVATAR_SIZE,
                // Grows into the details' large picture when the contact opens.
                modifier = if (sharedAvatar) {
                    Modifier.sharedTextAcrossScreens(SharedKeys.avatar("contact-${contact.id}"))
                } else {
                    Modifier
                },
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                remember(displayName, nameRanges, highlight) { highlightRanges(displayName, nameRanges, highlight) },
                style = ParloThemeExtras.typography.listTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    remember(subtitle, subtitleRanges, highlight) {
                        highlightRanges(subtitle, subtitleRanges, highlight)
                    },
                    style = ParloThemeExtras.typography.listCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
