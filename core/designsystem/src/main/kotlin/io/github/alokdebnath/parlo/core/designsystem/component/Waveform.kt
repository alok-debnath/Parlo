package io.github.alokdebnath.parlo.core.designsystem.component

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.LruCache
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The loudness shape of an audio file as [bars] values from 0 to 1, for drawing a waveform.
 *
 * Rather than decoding the whole file, it seeks to each bar's point and decodes about a tenth
 * of a second there, so an hour-long call costs the same as a short one. Results are cached per
 * file version, and one file is never decoded twice at once.
 */
internal object Waveform {
    private val cache = LruCache<String, FloatArray>(64)
    private val lock = Mutex()

    /** [location] is a `content://` URI or a file path; see [setSource]. */
    suspend fun of(context: Context, location: String, bars: Int, fallbackDurationMillis: Long): FloatArray? {
        // A URI has no version to read, so its key is free and a hit never leaves the caller's thread. A file's
        // version is a disk read, so that one is looked up on IO.
        if (isUri(location)) cache.get(key(location, 0L, bars))?.let { return it }
        return withContext(Dispatchers.IO) {
            val version = if (isUri(location)) 0 else File(location).lastModified()
            val key = key(location, version, bars)
            cache.get(key) ?: lock.withLock {
                cache.get(key) ?: try {
                    decode(context, location, bars, fallbackDurationMillis * 1000)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }?.also { cache.put(key, it) }
            }
        }
    }

    private fun key(location: String, version: Long, bars: Int) = "$location#$version#$bars"

    private suspend fun decode(context: Context, location: String, bars: Int, fallbackDurationUs: Long): FloatArray? {
        val extractor = MediaExtractor().apply { setSource(context, location) }
        try {
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            val format = extractor.getTrackFormat(track)
            extractor.selectTrack(track)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                fallbackDurationUs
            }
            if (durationUs <= 0) return null
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val levels = FloatArray(bars) { bar ->
                    currentCoroutineContext().ensureActive()
                    extractor.seekTo(durationUs * (2L * bar + 1) / (2L * bars), MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    codec.flush()
                    windowRms(codec, extractor)
                }
                return normalise(levels)
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    /** Decodes from the current position until about [WINDOW_FRAMES] frames; their RMS. */
    private suspend fun windowRms(codec: MediaCodec, extractor: MediaExtractor): Float {
        val info = MediaCodec.BufferInfo()
        var channels = 1
        var float = false
        var energy = 0.0
        var frames = 0
        var idle = 0
        var inputDone = false
        while (frames < WINDOW_FRAMES && idle < MAX_IDLE_POLLS) {
            currentCoroutineContext().ensureActive()
            if (!inputDone) {
                val index = codec.dequeueInputBuffer(TIMEOUT_US)
                if (index >= 0) {
                    val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(index, 0, size, extractor.sampleTime.coerceAtLeast(0), 0)
                        extractor.advance()
                    }
                }
            }
            when (val out = codec.dequeueOutputBuffer(info, TIMEOUT_US)) {
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val output = codec.outputFormat
                    channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT, 1).coerceAtLeast(1)
                    float = output.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) ==
                        AudioFormat.ENCODING_PCM_FLOAT
                }

                MediaCodec.INFO_TRY_AGAIN_LATER -> idle++

                else -> if (out >= 0) {
                    idle = 0
                    val buffer = codec.getOutputBuffer(out)!!.order(ByteOrder.LITTLE_ENDIAN)
                    val (e, n) = frameEnergy(buffer, channels, float)
                    energy += e
                    frames += n
                    codec.releaseOutputBuffer(out, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        }
        return if (frames == 0) 0f else sqrt(energy / frames).toFloat()
    }

    /** Sum of squared frame values (channels averaged, so both sides of a call count) and frames. */
    private fun frameEnergy(buffer: ByteBuffer, channels: Int, float: Boolean): Pair<Double, Int> {
        var energy = 0.0
        var frames = 0
        if (float) {
            val samples = buffer.asFloatBuffer()
            var i = samples.position()
            while (i + channels <= samples.limit()) {
                var sum = 0.0
                for (c in 0 until channels) sum += samples.get(i + c)
                val v = sum / channels
                energy += v * v
                frames++
                i += channels
            }
        } else {
            val samples = buffer.asShortBuffer()
            var i = samples.position()
            while (i + channels <= samples.limit()) {
                var sum = 0.0
                for (c in 0 until channels) sum += samples.get(i + c) / 32768.0
                val v = sum / channels
                energy += v * v
                frames++
                i += channels
            }
        }
        return energy to frames
    }

    /** Scales by the 95th percentile, so one click doesn't flatten the rest; lifts quiet speech. */
    private fun normalise(levels: FloatArray): FloatArray {
        val sorted = levels.sorted()
        val reference = sorted[((sorted.size - 1) * 0.95f).toInt()].takeIf { it > 0f }
            ?: return FloatArray(levels.size)
        return FloatArray(levels.size) { sqrt((levels[it] / reference).coerceIn(0f, 1f)) }
    }

    private const val TIMEOUT_US = 5_000L
    private const val WINDOW_FRAMES = 4_800
    private const val MAX_IDLE_POLLS = 200
}

internal fun isUri(location: String) = location.startsWith("content://")

/** Points the extractor at a `content://` URI (a clip in shared storage) or a file path. */
private fun MediaExtractor.setSource(context: Context, location: String) {
    if (isUri(location)) setDataSource(context, Uri.parse(location), null) else setDataSource(location)
}
