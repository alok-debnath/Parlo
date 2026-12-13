package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.AudioClipPlayer
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDuration
import io.github.alokdebnath.parlo.core.designsystem.format.rememberTimeOfDay
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.model.Recording
import io.github.alokdebnath.parlo.core.model.VoiceMessage

/**
 * The small marks that say a call has a voice message (with a dot while it is unheard) and/or a
 * recording. Shown under a call's time in Recents and on the call's row in its history.
 */
@Composable
internal fun ClipMarks(recordings: List<Recording>, voiceMessages: List<VoiceMessage>, modifier: Modifier = Modifier) {
    if (recordings.isEmpty() && voiceMessages.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (voiceMessages.isNotEmpty()) {
            VoiceMessageMark(unheard = voiceMessages.any { it.isNew })
        }
        if (recordings.isNotEmpty()) {
            Icon(
                ParloIcons.Microphone,
                contentDescription = stringResource(R.string.feature_recents_has_recording),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Players for everything a call has: its voice messages (marked heard when played) and its
 * recordings. When there is more than one, each says when it was made so they can be told apart.
 */
@Composable
internal fun CallClipPlayers(
    recordings: List<Recording>,
    voiceMessages: List<VoiceMessage>,
    onPlayVoiceMessage: (VoiceMessage) -> Unit,
    modifier: Modifier = Modifier,
    /** Starts the first recording as the players open, for a player opened by a Play button. */
    autoPlayFirst: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        voiceMessages.forEach { message ->
            key("vm", message.id) {
                if (voiceMessages.size > 1) VoiceMessageLabel(message)
                AudioClipPlayer(
                    location = message.location,
                    durationMillis = message.duration.inWholeMilliseconds,
                    playLabel = stringResource(R.string.feature_recents_play_voice_message),
                    pauseLabel = stringResource(R.string.feature_recents_pause_voice_message),
                    unavailableLabel = stringResource(R.string.feature_recents_recording_unavailable),
                    positionLabel = stringResource(R.string.feature_recents_recording_position),
                    onPlay = { onPlayVoiceMessage(message) },
                )
            }
        }
        recordings.forEachIndexed { index, recording ->
            key("rec", recording.id) {
                if (recordings.size > 1) {
                    // "6:24 PM · 0:21", the same quiet label voice messages get.
                    Text(
                        rememberTimeOfDay(recording.startedAt.toEpochMilliseconds()) + " · " +
                            rememberDuration(recording.duration.inWholeSeconds),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 2.dp),
                    )
                }
                AudioClipPlayer(
                    location = recording.location,
                    durationMillis = recording.duration.inWholeMilliseconds,
                    playLabel = stringResource(R.string.feature_recents_play_recording),
                    pauseLabel = stringResource(R.string.feature_recents_pause_recording),
                    unavailableLabel = stringResource(R.string.feature_recents_recording_unavailable),
                    positionLabel = stringResource(R.string.feature_recents_recording_position),
                    autoPlay = autoPlayFirst && index == 0,
                )
            }
        }
    }
}
