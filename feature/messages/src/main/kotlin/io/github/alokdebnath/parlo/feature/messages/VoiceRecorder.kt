package io.github.alokdebnath.parlo.feature.messages

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Log
import io.github.alokdebnath.parlo.core.messaging.CaptureFiles
import java.io.File

/**
 * Records one voice message to an AMR-NB file (`audio/amr`): the narrowband speech format every
 * carrier's MMS centre and every phone takes, about 1.5 KB a second, so [MAX_MILLIS] of it still
 * fits the usual 300 KB message limit.
 *
 * One recording at a time: [start], then [finish] for the file or [cancel] to throw it away.
 */
internal class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    /** Called on the main thread when the recorder stops itself at [MAX_MILLIS]; call [finish] from it. */
    var onLimitReached: (() -> Unit)? = null

    val active: Boolean get() = recorder != null

    /** Milliseconds recorded so far. */
    val elapsedMillis: Long get() = if (active) System.currentTimeMillis() - startedAt else 0L

    /** How loud it is right now, from 0 to 1. */
    val level: Float
        get() = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
            .let { (it / PEAK_AMPLITUDE).coerceIn(0f, 1f) }

    /** Starts recording; false when the microphone isn't available. */
    @Suppress("DEPRECATION") // The no-argument constructor is the only one before Android 12.
    fun start(): Boolean {
        cancel()
        val target = CaptureFiles.create(context, "voice", "amr")
        val created = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        return try {
            created.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.AMR_NB)
                setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
                setAudioSamplingRate(SAMPLE_RATE)
                setMaxDuration(MAX_MILLIS)
                setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onLimitReached?.invoke()
                }
                setOutputFile(target.absolutePath)
                prepare()
                start()
            }
            recorder = created
            file = target
            startedAt = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            Log.w(TAG, "Could not start recording", e)
            created.release()
            target.delete()
            false
        }
    }

    /** Stops and returns the recording; null when it was too short to be a message. */
    fun finish(): Uri? {
        val running = recorder ?: return null
        val target = file
        val length = elapsedMillis
        recorder = null
        file = null
        val stopped = runCatching { running.stop() }.isSuccess
        running.release()
        if (target == null) return null
        if (!stopped || length < MIN_MILLIS) {
            target.delete()
            return null
        }
        return CaptureFiles.uriOf(context, target)
    }

    /** Stops and deletes the recording, if there is one. */
    fun cancel() {
        val running = recorder ?: return
        recorder = null
        runCatching { running.stop() }
        running.release()
        file?.delete()
        file = null
    }

    companion object {
        const val MAX_MILLIS = 150_000
        private const val MIN_MILLIS = 700L
        private const val SAMPLE_RATE = 8000
        private const val PEAK_AMPLITUDE = 12_000f
        private const val TAG = "VoiceRecorder"
    }
}
