package io.github.alokdebnath.parlo.recorder.daemon

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Records one call: by default both sides of the cellular call from
 * [MediaRecorder.AudioSource.VOICE_CALL] (the call assistant asks for the caller's side only),
 * encoded as an ADTS stream and remuxed to MPEG-4 after capture.
 *
 * The file is written as `<id>.part` and renamed to `<id>.m4a` only once the muxer has finished
 * it, so a crash never leaves a broken file that looks finished.
 */
internal class CallCapture(
    override val id: String,
    private val directory: File,
    private val source: Int = MediaRecorder.AudioSource.VOICE_CALL,
    private val channelMasks: List<Int> = listOf(AudioFormat.CHANNEL_IN_STEREO, AudioFormat.CHANNEL_IN_MONO),
    /** When set, the capture ends by itself as this decides, and a dead audio feed ends it quietly. */
    private val detector: MessageEndDetector? = null,
) : CaptureSession {
    private val file = File(directory, "$id.${Protocol.FILE_EXTENSION}")

    @Volatile private var stopping = false

    @Volatile override var peakLevel = 0
        private set

    /** Why the capture ended by itself; [EndReason.None] while it runs or after a manual stop. */
    @Volatile var endReason = EndReason.None
        private set

    val speechMillis: Long get() = detector?.speechMillis ?: 0

    @Volatile private var framesRead = 0L
    private var result: StopResult? = null
    private var sampleRate = 48_000
    private var interrupted = false
    private val startedAt = SystemClock.elapsedRealtime()
    private var thread: Thread? = null

    @Volatile private var failure: Throwable? = null

    /** True once the capture thread died with an error; the daemon's log says what. */
    val hasFailed: Boolean get() = failure != null

    override val elapsedMillis: Long get() = SystemClock.elapsedRealtime() - startedAt

    /** Opens the capture and starts recording on a worker thread; throws if the capture can't open. */
    fun start() {
        check(CaptureFiles.hasSpace(directory)) { "Insufficient recording space" }
        val record = openRecord()
        sampleRate = record.sampleRate
        val channels = record.channelCount
        var encoder: MediaCodec? = null
        val output: FileOutputStream
        try {
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(
                MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE_PER_CHANNEL * channels)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, CHUNK_BYTES)
                },
                null,
                null,
                MediaCodec.CONFIGURE_FLAG_ENCODE,
            )
            encoder.start()
            output = CaptureFiles.open(directory, id)
        } catch (e: Throwable) {
            record.release()
            encoder?.release()
            throw e
        }
        DaemonLog.info("Recording $id: ${sampleRate}Hz, $channels channel(s)")
        thread = Thread({ run(record, encoder, output, channels) }, "capture-$id").apply { start() }
    }

    /** Stops, finishes the file and returns what was recorded. Blocks until the file is complete. */
    @Synchronized
    override fun stop(): StopResult {
        result?.let { return it }
        stopping = true
        thread?.join(STOP_TIMEOUT_MILLIS)
        // A slow worker still owns the .part file. It may finish after the client times out.
        val finished = thread?.isAlive == false
        val ok = finished && file.isFile
        val duration = framesRead * 1000 / sampleRate
        DaemonLog.info("Stopped $id: ok=$ok, ${duration}ms, peak=$peakLevel")
        return StopResult(
            ok = ok,
            id = id,
            bytes = if (ok) file.length() else 0,
            durationMillis = duration,
            peakLevel = peakLevel,
            fault = if (ok && failure == null && !interrupted) Fault.None else Fault.RecordingStopped,
        ).also { result = it }
    }

    private fun run(initial: AudioRecord, encoder: MediaCodec, output: FileOutputStream, channels: Int) {
        val pcm = ByteArray(CHUNK_BYTES)
        val info = MediaCodec.BufferInfo()
        val adts = Adts(sampleRate, channels)
        val packet = ByteArray(8191)
        val feed = Feed(initial, channels)
        var inputDone = false
        var bytes = 0L
        var nextSync = SystemClock.elapsedRealtime() + SYNC_INTERVAL
        try {
            while (true) {
                if (!inputDone) {
                    val index = encoder.dequeueInputBuffer(TIMEOUT_MICROS)
                    if (index >= 0) {
                        val buffer = encoder.getInputBuffer(index)!!
                        val pts = framesRead * 1_000_000 / sampleRate
                        val read = if (stopping) -1 else feed.read(pcm, minOf(pcm.size, buffer.capacity()))
                        if (read <= 0) {
                            if (!stopping) {
                                check(framesRead > 0) { "Reading call audio failed ($read)" }
                                interrupted = detector == null
                                endReason = EndReason.CallEnded
                            }
                            encoder.queueInputBuffer(index, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            buffer.clear()
                            buffer.put(pcm, 0, read)
                            val level = measure(pcm, read)
                            encoder.queueInputBuffer(index, 0, read, pts, 0)
                            val frames = read / (BYTES_PER_SAMPLE * channels)
                            framesRead += frames
                            detector?.feed(level, frames * 1000L / sampleRate)?.let {
                                endReason = it
                                stopping = true
                            }
                        }
                    }
                }
                val out = encoder.dequeueOutputBuffer(info, TIMEOUT_MICROS)
                if (out < 0) continue
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    adts.header(packet, info.size)
                    val data = encoder.getOutputBuffer(out)!!
                    data.position(info.offset)
                    data.get(packet, Adts.HEADER, info.size)
                    output.write(packet, 0, Adts.HEADER + info.size)
                    bytes += Adts.HEADER + info.size
                    val now = SystemClock.elapsedRealtime()
                    if (now >= nextSync) {
                        output.fd.sync()
                        nextSync = now + SYNC_INTERVAL
                        // Leave room for the second copy needed while building the MP4.
                        if (directory.usableSpace < bytes + 1024 * 1024) {
                            interrupted = true
                            stopping = true
                        }
                    }
                }
                encoder.releaseOutputBuffer(out, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        } catch (e: Throwable) {
            failure = e
            DaemonLog.error("Recording $id failed", e)
        } finally {
            runCatching { feed.close() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { output.use { it.fd.sync() } }
            if (!CaptureFiles.finish(directory, id)) failure = IllegalStateException("Could not finalize $id")
        }
    }

    /** Keep the configured encoder. Replace only the recorder and account for the missing PCM. */
    private inner class Feed(private var record: AudioRecord, private val channels: Int) {
        private var silence = 0L
        private var retries = 0

        fun read(pcm: ByteArray, limit: Int): Int {
            while (!stopping) {
                if (silence > 0) {
                    val count = minOf(silence, (limit / (channels * BYTES_PER_SAMPLE)).toLong())
                    silence -= count
                    val length = count.toInt() * channels * BYTES_PER_SAMPLE
                    pcm.fill(0, 0, length)
                    return length
                }
                val before = SystemClock.elapsedRealtime()
                val n = try {
                    record.read(pcm, 0, limit)
                } catch (_: IllegalStateException) {
                    AudioRecord.ERROR_INVALID_OPERATION
                }
                if (n > 0) {
                    retries = 0
                    return n
                }
                if (detector != null || stopping) return n
                close()
                val mask = if (channels == 1) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_IN_STEREO
                var replacement: AudioRecord? = null
                while (!stopping && replacement == null) {
                    val wait = reopenDelay(retries++) ?: break
                    Thread.sleep(wait)
                    if (!stopping) replacement = runCatching { startRecord(mask, sampleRate) }.getOrNull()
                }
                record = replacement ?: return n
                silence = gapFrames(SystemClock.elapsedRealtime() - before, sampleRate)
            }
            return -1
        }

        fun close() {
            runCatching { record.stop() }
            record.release()
        }
    }

    /**
     * Remembers the loudest 16-bit sample, so an all-silent capture can be reported, and returns
     * the chunk's RMS level, which the message-end detector uses.
     */
    private fun measure(pcm: ByteArray, length: Int): Int {
        var peak = 0
        var squares = 0.0
        var count = 0
        var i = 0
        while (i + 1 < length) {
            val sample = ((pcm[i].toInt() and 0xFF) or (pcm[i + 1].toInt() shl 8)).toShort().toInt()
            peak = maxOf(peak, abs(sample))
            squares += sample.toDouble() * sample
            count++
            i += BYTES_PER_SAMPLE
        }
        peakLevel = maxOf(peakLevel, peak)
        return if (count == 0) 0 else sqrt(squares / count).toInt()
    }

    /** Stereo first; some phones only open the call audio in mono. */
    @SuppressLint("MissingPermission") // The shell user holds RECORD_AUDIO and CAPTURE_AUDIO_OUTPUT.
    private fun openRecord(): AudioRecord = openCallAudio(channelMasks, ::startRecord)

    @SuppressLint("MissingPermission")
    private fun startRecord(mask: Int, rate: Int): AudioRecord {
        val record = buildRecord(mask, rate)
        try {
            check(record.state == AudioRecord.STATE_INITIALIZED)
            record.startRecording()
            check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            check(record.sampleRate == rate && record.channelCount == if (mask == AudioFormat.CHANNEL_IN_MONO) 1 else 2)
            return record
        } catch (e: Throwable) {
            record.release()
            throw e
        }
    }

    @SuppressLint("MissingPermission")
    private fun buildRecord(channelMask: Int, rate: Int): AudioRecord {
        val minBuffer = AudioRecord.getMinBufferSize(rate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
        val bufferSize = maxOf(minBuffer * BUFFER_MULTIPLIER, CHUNK_BYTES * 2)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AudioRecord.Builder()
                .setContext(ShellEnvironment.context)
                .setAudioSource(source)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(channelMask)
                        .build(),
                )
                .setBufferSizeInBytes(bufferSize)
                .build()
        } else {
            // Before Android 12 AudioRecord takes the package from ActivityThread, which
            // ShellEnvironment points at the shell package.
            AudioRecord(
                source,
                rate,
                channelMask,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        }
    }

    private companion object {
        const val BIT_RATE_PER_CHANNEL = 48_000
        const val BYTES_PER_SAMPLE = 2
        const val CHUNK_BYTES = 4096
        const val BUFFER_MULTIPLIER = 8
        const val TIMEOUT_MICROS = 10_000L
        const val SYNC_INTERVAL = 5_000L
        const val STOP_TIMEOUT_MILLIS = 10_000L
    }
}

/** The phone would not open the call audio. */
internal class CallAudioUnavailable(cause: Throwable?) : IllegalStateException("The call audio is not available", cause)

/** What the app is told about an error the daemon caught. */
internal fun Throwable.toFault(): Fault = if (this is CallAudioUnavailable) Fault.AudioUnavailable else Fault.Failed

/** Preserve the preferred channel order at each rate. Never substitute a microphone source. */
internal fun <T> openCallAudio(masks: List<Int>, open: (Int, Int) -> T): T {
    var lastError: Exception? = null
    for (rate in intArrayOf(48_000, 44_100, 16_000)) {
        for (mask in masks) {
            try {
                return open(mask, rate)
            } catch (e: SecurityException) {
                throw CallAudioUnavailable(e)
            } catch (e: Exception) {
                lastError = e
            }
        }
    }
    throw CallAudioUnavailable(lastError)
}
