package io.github.alokdebnath.parlo.core.recorder

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Records the user's own greeting as a 16-bit mono PCM WAV, which the recorder daemon plays into
 * the call. The caller needs the RECORD_AUDIO permission.
 */
object GreetingRecorder {
    const val SAMPLE_RATE = 16_000
    const val MAX_MILLIS = 30_000L

    /**
     * Records into [target] until [stopRequested] returns true or [MAX_MILLIS] pass. Returns the length in milliseconds, or 0 (and no file) when nothing could
     * be recorded. [onElapsed] is called as audio arrives.
     */
    @SuppressLint("MissingPermission")
    suspend fun record(target: File, stopRequested: () -> Boolean, onElapsed: (Long) -> Unit = {}): Long =
        withContext(Dispatchers.IO) {
            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuffer <= 0) return@withContext 0L
            val bufferSize = maxOf(minBuffer, SAMPLE_RATE / 5 * 2)
            val audio = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize,
                )
            } catch (_: SecurityException) {
                return@withContext 0L
            }
            if (audio.state != AudioRecord.STATE_INITIALIZED) {
                audio.release()
                return@withContext 0L
            }
            target.parentFile?.mkdirs()
            var dataBytes = 0
            val maxBytes = (SAMPLE_RATE * 2L * MAX_MILLIS / 1000).toInt()
            try {
                RandomAccessFile(target, "rw").use { file ->
                    file.setLength(0)
                    file.write(WavFile.header(SAMPLE_RATE, 1, 0))
                    val buffer = ByteArray(bufferSize)
                    audio.startRecording()
                    try {
                        while (dataBytes < maxBytes) {
                            coroutineContext.ensureActive()
                            if (stopRequested()) break
                            val read = audio.read(buffer, 0, minOf(buffer.size, maxBytes - dataBytes))
                            if (read <= 0) break
                            file.write(buffer, 0, read)
                            dataBytes += read
                            onElapsed(dataBytes * 1000L / (SAMPLE_RATE * 2))
                        }
                    } finally {
                        runCatching { audio.stop() }
                        WavFile.finish(file, SAMPLE_RATE, 1, dataBytes)
                    }
                }
            } catch (_: IllegalStateException) {
                // The microphone is in use (a call, another app): nothing usable was recorded.
                dataBytes = 0
            } catch (_: IOException) {
                dataBytes = 0
            } catch (_: SecurityException) {
                dataBytes = 0
            } finally {
                audio.release()
            }
            if (dataBytes == 0) target.delete()
            dataBytes * 1000L / (SAMPLE_RATE * 2)
        }
}
