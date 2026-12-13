package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.data.updates.UpdateFailure
import io.github.alokdebnath.parlo.core.data.updates.UpdateStatus
import io.github.alokdebnath.parlo.core.data.updates.installPermissionIntent
import io.github.alokdebnath.parlo.core.data.updates.isWorking
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.rememberIntentLauncher
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.recording.ResumeAction

/**
 * One notice card: a tinted icon, what needs a look in a line or two, a text action and a cross.
 * The words read as one item for TalkBack; the action and the cross are their own buttons.
 */
@Composable
internal fun NoticeCard(
    notice: RecentsNotice,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val (icon, container, content) = when (notice) {
        is RecentsNotice.RecordingPaused -> Triple(
            ParloIcons.MicrophoneSlash,
            colors.surfaceContainerHighest,
            colors.onSurfaceVariant,
        )

        is RecentsNotice.NewVoiceMessages -> Triple(
            ParloIcons.Voicemail,
            colors.primaryContainer,
            colors.onPrimaryContainer,
        )

        is RecentsNotice.AppUpdate -> Triple(
            ParloIcons.TrayArrowDown,
            colors.secondaryContainer,
            colors.onSecondaryContainer,
        )
    }
    val (title, summary, action) = when (notice) {
        is RecentsNotice.RecordingPaused -> {
            val both = notice.voicemailToo
            Triple(
                stringResource(
                    if (both) R.string.feature_recents_notice_paused_both else R.string.feature_recents_notice_paused,
                ),
                when {
                    notice.starting && notice.action == ResumeAction.StartsItself ->
                        stringResource(R.string.feature_recents_notice_starting_itself)

                    notice.starting -> stringResource(R.string.feature_recents_notice_starting)

                    both && notice.noCarrierBackup ->
                        stringResource(R.string.feature_recents_notice_paused_no_backup_summary)

                    both -> stringResource(R.string.feature_recents_notice_paused_both_summary)

                    else -> stringResource(R.string.feature_recents_notice_paused_summary)
                },
                stringResource(
                    when (notice.action) {
                        ResumeAction.OpenSetup -> R.string.feature_recents_notice_set_up
                        ResumeAction.StartsItself -> R.string.feature_recents_notice_try_again
                        ResumeAction.TurnOn -> R.string.feature_recents_notice_turn_on
                    },
                ),
            )
        }

        is RecentsNotice.NewVoiceMessages -> Triple(
            pluralStringResource(R.plurals.feature_recents_notice_voice_messages, notice.count, notice.count),
            stringResource(R.string.feature_recents_notice_voice_messages_summary),
            stringResource(R.string.feature_recents_notice_listen),
        )

        is RecentsNotice.AppUpdate -> Triple(
            stringResource(R.string.feature_recents_notice_update, notice.version),
            updateSummary(notice.status),
            stringResource(
                when (notice.status) {
                    is UpdateStatus.NeedsPermission -> R.string.feature_recents_notice_update_allow
                    is UpdateStatus.Installing -> R.string.feature_recents_notice_update_show_again
                    is UpdateStatus.Failed -> R.string.feature_recents_notice_try_again
                    else -> R.string.feature_recents_notice_update_action
                },
            ),
        )
    }
    val busy = (notice is RecentsNotice.RecordingPaused && notice.starting) ||
        (notice is RecentsNotice.AppUpdate && notice.status.isWorking)
    // Icon and words on top, the action under them in line with the words (past the icon);
    // the words wrap instead of being cut off.
    Column(modifier.fillMaxWidth().padding(start = ParloSpacing.rowInset, end = 6.dp, top = 14.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(container), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
            }
            Column(
                Modifier.weight(1f).padding(top = 1.dp).semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                AnimatedContent(
                    targetState = title,
                    transitionSpec = { fadeIn(ParloMotion.standard()).togetherWith(fadeOut(ParloMotion.standard())) },
                    label = "notice title",
                ) { text ->
                    Text(text, style = ParloThemeExtras.typography.listTitle, color = colors.onSurface)
                }
                AnimatedContent(
                    targetState = summary,
                    transitionSpec = { fadeIn(ParloMotion.standard()).togetherWith(fadeOut(ParloMotion.standard())) },
                    label = "notice summary",
                    // Announces "Starting…" once, as the summary changes; the button stays quiet.
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                ) { text ->
                    Text(text, style = ParloThemeExtras.typography.listCaption, color = colors.onSurfaceVariant)
                }
            }
            ParloIconButton(
                ParloIcons.X,
                contentDescription = stringResource(R.string.feature_recents_notice_dismiss, title),
                onClick = onDismiss,
                tint = colors.onSurfaceVariant,
                iconSize = 18,
                enabled = !busy && (notice !is RecentsNotice.AppUpdate || notice.canDismiss),
                modifier = Modifier.offset(y = (-8).dp),
            )
        }
        // Icon 40dp + gap 14dp, less the 22dp the button pads its text by.
        Row(Modifier.padding(start = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(
                visible = busy,
                enter = fadeIn(ParloMotion.standard()) + expandHorizontally(ParloMotion.gentle()),
                exit = fadeOut(ParloMotion.standard()) + shrinkHorizontally(ParloMotion.gentle()),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(end = 8.dp).size(18.dp),
                    strokeWidth = 2.dp,
                )
            }
            ParloButton(text = action, onClick = onAction, style = ButtonStyle.Text, enabled = !busy)
        }
    }
}

/** What the update card says for where updating stands. */
@Composable
private fun updateSummary(status: UpdateStatus.WithUpdate): String = when (status) {
    is UpdateStatus.Available -> stringResource(R.string.feature_recents_notice_update_summary)

    is UpdateStatus.Downloading ->
        // In steps of ten, so the words (and TalkBack) aren't busy with every percent.
        stringResource(R.string.feature_recents_notice_update_downloading, (status.progress * 10).toInt() * 10)

    is UpdateStatus.Verifying -> stringResource(R.string.feature_recents_notice_update_verifying)

    is UpdateStatus.NeedsPermission -> stringResource(R.string.feature_recents_notice_update_permission)

    is UpdateStatus.Installing -> stringResource(R.string.feature_recents_notice_update_installing)

    is UpdateStatus.Failed -> stringResource(
        when (status.reason) {
            UpdateFailure.Download -> R.string.feature_recents_notice_update_failed_download
            UpdateFailure.NotGenuine -> R.string.feature_recents_notice_update_failed_genuine
            UpdateFailure.NotNewer -> R.string.feature_recents_notice_update_failed_newer
            UpdateFailure.Install -> R.string.feature_recents_notice_update_failed_install
        },
    )
}

/**
 * The update card's action, [onUpdate]. When updating waits for Android's "Install unknown apps"
 * switch and it is still off, that screen opens too; the updater carries on by itself once the user
 * comes back with it on.
 */
@Composable
internal fun rememberUpdateAction(onUpdate: () -> Unit): (RecentsNotice.AppUpdate) -> Unit {
    val context = LocalContext.current
    val open = rememberIntentLauncher()
    return remember(context, open, onUpdate) {
        { notice ->
            val blocked = !context.packageManager.canRequestPackageInstalls()
            if (notice.status is UpdateStatus.NeedsPermission && blocked) {
                open(installPermissionIntent(context.packageName))
            }
            onUpdate()
        }
    }
}
