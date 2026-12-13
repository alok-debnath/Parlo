package io.github.alokdebnath.parlo.core.recorder

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.model.GreetingSlot
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * The user's recorded greeting: where it lives, how long it is, and recording and playing it.
 * All disk and decoder work runs on [Dispatchers.IO].
 */
@Singleton
class GreetingClip @Inject constructor(@ApplicationContext context: Context) {
    private val directory = File(context.filesDir, "greeting")

    /**
     * The WAV the call assistant plays into calls for [slot]. The standard greeting keeps the name
     * it had before there was a second one.
     */
    fun file(slot: GreetingSlot) = File(
        directory,
        when (slot) {
            GreetingSlot.Standard -> "greeting.wav"
            GreetingSlot.Unknown -> "greeting_unknown.wav"
        },
    )

    /** The clip's length in milliseconds, or null when there is no recording. */
    suspend fun lengthMillis(slot: GreetingSlot): Long? = withContext(Dispatchers.IO) {
        val file = file(slot)
        if (!file.isFile) return@withContext null
        // 16-bit mono at the recorder's sample rate, after the WAV header.
        (file.length() - WavFile.HEADER_BYTES).coerceAtLeast(0) * 1000L / (GreetingRecorder.SAMPLE_RATE * 2)
    }

    /**
     * Records a new greeting for [slot] from the microphone until [stopRequested] returns true, replacing the
     * old one only once it is complete. Returns the length in milliseconds, or 0 when nothing was
     * kept. Needs the RECORD_AUDIO permission.
     */
    suspend fun record(slot: GreetingSlot, stopRequested: () -> Boolean, onElapsed: (Long) -> Unit): Long =
        withContext(Dispatchers.IO) {
            val tmp = File(directory, "recording-${slot.name}.tmp").apply { parentFile?.mkdirs() }
            try {
                val millis = GreetingRecorder.record(tmp, stopRequested, onElapsed)
                if (millis > 0 && tmp.renameTo(file(slot))) millis else 0L
            } finally {
                // Also on cancellation: never leave a half-written file behind.
                withContext(NonCancellable) { tmp.delete() }
            }
        }

    suspend fun delete(slot: GreetingSlot) {
        withContext(Dispatchers.IO) { file(slot).delete() }
    }

    /**
     * Starts playing the greeting. [onEnded] is called on the main thread when it finishes
     * (`failed` false) or errors (`failed` true). Returns null when it can't be played.
     */
    suspend fun play(slot: GreetingSlot, onEnded: (failed: Boolean) -> Unit): Playback? {
        // Created here so its callbacks arrive on the caller's thread.
        val player = MediaPlayer()
        return try {
            withContext(Dispatchers.IO) {
                player.setDataSource(file(slot).path)
                player.prepare()
            }
            player.setOnCompletionListener { onEnded(false) }
            player.setOnErrorListener { _, _, _ ->
                onEnded(true)
                true
            }
            player.start()
            Playback(player)
        } catch (e: CancellationException) {
            player.release()
            throw e
        } catch (e: Exception) {
            // Any failure (a missing file, a bad source, a denied read) frees the player.
            Log.w(TAG, "Could not play the greeting", e)
            player.release()
            null
        }
    }

    /** A greeting that is playing. */
    class Playback internal constructor(private val player: MediaPlayer) {
        fun release() = player.release()
    }
}

private const val TAG = "GreetingClip"
