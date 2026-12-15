package io.github.alokdebnath.parlo.feature.messages

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.AudioClipPlayer
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A voice message (or any audio part) in a bubble: play and pause, the waveform as a scrubbable
 * progress bar, and the length, which becomes the playing position as it runs. Only one thing
 * plays at a time through the shared output choice; playback stops when the bubble leaves the screen.
 *
 * [mine] picks the pill's fill: on the accent bubble it is raised from the overlay layer, on the
 * other person's grey bubble from the card layer. [contentType] is the part's MIME type, for
 * parts the system can't sniff by themselves (it is not needed to play).
 */
@Composable
internal fun AudioMessage(uri: Uri, contentType: String, mine: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val location = uri.toString()
    val duration by produceState(0L, location, contentType) {
        value = withContext(Dispatchers.IO) { durationOf(context, uri) }
    }
    AudioClipPlayer(
        location = location,
        durationMillis = duration,
        playLabel = stringResource(R.string.feature_messages_audio_play),
        pauseLabel = stringResource(R.string.feature_messages_audio_pause),
        unavailableLabel = stringResource(R.string.feature_messages_audio_unavailable),
        positionLabel = stringResource(R.string.feature_messages_audio_position),
        modifier = modifier.widthIn(min = 220.dp),
        backdrop = if (mine) Backdrop.Overlay else Backdrop.Card,
    )
}

/** How long the clip runs, in milliseconds; 0 when it can't be read. */
private fun durationOf(context: Context, uri: Uri): Long {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } catch (e: Exception) {
        0L
    } finally {
        retriever.release()
    }
}
