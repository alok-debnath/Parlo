package io.github.alokdebnath.parlo.feature.recordings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.AudioClipPlayer
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ClipPlayButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.SelectableLeading
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn

/** The audio a [ClipRow] plays. */
internal class ClipSource(
    /** A `content://` URI or a file path. */
    val location: String,
    val durationMillis: Long,
    /** Shown on the row's play button while it is not playing. */
    val idleIcon: ImageVector,
)

/** The words TalkBack reads for a clip's player. */
internal class ClipLabels(val play: String, val pause: String, val unavailable: String)

/**
 * One clip in a list of clips, for the recordings and voice messages pages: avatar, title and a
 * caption line, a play button, and, when [expanded], the full player with [actions] under it.
 * Selecting swaps the avatar for a tick.
 */
@Composable
internal fun ClipRow(
    title: String,
    avatarName: String?,
    caption: String,
    clip: ClipSource,
    labels: ClipLabels,
    expanded: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** A small mark before the caption, such as a call's direction. */
    captionIcon: ImageVector? = null,
    captionIconLabel: String? = null,
    /** A dot after the title while the clip has not been played. */
    unheard: Boolean = false,
    onPlay: () -> Unit = {},
    actions: @Composable RowScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .pressable(
                onClick = onClick,
                onLongClick = onLongClick,
                role = if (selecting) Role.Checkbox else Role.Button,
                pressedScale = PressScale.Row,
                highlight = true,
            )
            .semantics {
                if (selecting) this.selected = selected
            },
    ) {
        Row(
            Modifier.padding(start = ROW_START, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ROW_GAP),
        ) {
            SelectableLeading(selecting = selecting, selected = selected, size = AVATAR_SIZE) {
                Avatar(name = avatarName, size = AVATAR_SIZE)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        title,
                        style = ParloThemeExtras.typography.listTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    UnheardDot(visible = unheard)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (captionIcon != null) {
                        Icon(
                            captionIcon,
                            contentDescription = captionIconLabel,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        caption,
                        style = ParloThemeExtras.typography.listCaption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = if (captionIcon != null) 6.dp else 0.dp),
                    )
                }
            }
            AnimatedVisibility(
                visible = !expanded && !selecting,
                enter = fadeIn(ParloMotion.standard()),
                exit = fadeOut(ParloMotion.standard()),
            ) {
                ClipPlayButton(
                    location = clip.location,
                    durationMillis = clip.durationMillis,
                    idleIcon = clip.idleIcon,
                    playLabel = labels.play,
                    pauseLabel = labels.pause,
                    unavailableLabel = labels.unavailable,
                    idleTint = MaterialTheme.colorScheme.onSurface,
                    container = MaterialTheme.colorScheme.raisedOn(Backdrop.Card),
                    onPlay = onPlay,
                )
            }
        }
        // Expanded: the full player with its waveform, and what you can do with the clip.
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
        ) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                AudioClipPlayer(
                    location = clip.location,
                    durationMillis = clip.durationMillis,
                    playLabel = labels.play,
                    pauseLabel = labels.pause,
                    unavailableLabel = labels.unavailable,
                    positionLabel = stringResource(R.string.feature_recordings_position),
                    onPlay = onPlay,
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    content = actions,
                )
            }
        }
    }
}

/** A round action under an expanded [ClipRow]. */
@Composable
internal fun ClipAction(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = Color.Unspecified) {
    ParloIconButton(
        icon,
        contentDescription = label,
        onClick = onClick,
        tint = tint,
        container = MaterialTheme.colorScheme.raisedOn(Backdrop.Card),
    )
}

@Composable
private fun UnheardDot(visible: Boolean) {
    val description = stringResource(R.string.feature_recordings_voice_unheard)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(ParloMotion.standard()),
        exit = fadeOut(ParloMotion.standard()),
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .semantics { contentDescription = description },
        )
    }
}

private val ROW_START = 16.dp
private val AVATAR_SIZE = 44.dp
private val ROW_GAP = 16.dp

/** Where a clip's text starts: the divider under a row begins here. */
internal val CLIP_TEXT_START = ROW_START + AVATAR_SIZE + ROW_GAP
