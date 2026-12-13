package io.github.alokdebnath.parlo.recorder.daemon

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Records one call: by default both sides of the cellular call from
 * [MediaRecorder.AudioSource.VOICE_CALL] (the call assistant asks for the caller's side only),
 * encoded as AAC in an MPEG-4 file.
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
    private val partFile = File(directory, "$id.part")
    val file = File(directory, "$id.${Protocol.FILE_EXTENSION}")

    @Volatile private var stopping = false

    @Volatile override var peakLevel = 0
        private set

    /** Why the capture ended by itself; [EndReason.None] while it runs or after a manual stop. */
    @Volatile var endReason = EndReason.None
        private set

    val speechMillis: Long get() = detector?.speechMillis ?: 0

    @Volatile private var framesRead = 0L
    private var result: StopResult? = null
    private var sampleRate = SAMPLE_RATE
    private val startedAt = System.currentTimeMillis()
    private var thread: Thread? = null

    @Volatile private var failure: Throwable? = null

    /** True once the capture thread died with an error; the daemon's log says what. */
    val hasFailed: Boolean get() = failure != null

    override val elapsedMillis: Long get() = System.currentTimeMillis() - startedAt

    /** Opens the capture and starts recording on a worker thread; throws if the capture can't open. */
    fun start() {
        val record = openRecord()
        sampleRate = record.sampleRate
        val channels = record.channelCount
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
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
            muxer = MediaMuxer(partFile.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            record.startRecording()
            check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "The call audio could not be opened" }
            encoder.start()
        } catch (e: Throwable) {
            record.release()
            encoder?.release()
            muxer?.release()
            partFile.delete()
            throw e
        }
        DaemonLog.info("Recording $id: ${sampleRate}Hz, $channels channel(s)")
        thread = Thread({ run(record, encoder, muxer, channels) }, "capture-$id").apply { start() }
    }

    /** Stops, finishes the file and returns what was recorded. Blocks until the file is complete. */
    @Synchronized
    override fun stop(): StopResult {
        result?.let { return it }
        stopping = true
        thread?.join(STOP_TIMEOUT_MILLIS)
        val ok = failure == null && partFile.exists() && partFile.renameTo(file)
        if (!ok) partFile.delete()
        val duration = framesRead * 1000 / sampleRate
        DaemonLog.info("Stopped $id: ok=$ok, ${duration}ms, peak=$peakLevel")
        return StopResult(
            ok = ok,
            id = id,
            bytes = if (ok) file.length() else 0,
            durationMillis = duration,
            peakLevel = peakLevel,
            fault = if (failure == null) Fault.None else Fault.RecordingStopped,
        ).also { result = it }
    }

    private fun run(record: AudioRecord, encoder: MediaCodec, muxer: MediaMuxer, channels: Int) {
        val pcm = ByteArray(CHUNK_BYTES)
        val info = MediaCodec.BufferInfo()
        var track = -1
        var inputDone = false
        try {
            while (true) {
                if (!inputDone) {
                    val index = encoder.dequeueInputBuffer(TIMEOUT_MICROS)
                    if (index >= 0) {
                        val buffer = encoder.getInputBuffer(index)!!
                        val pts = framesRead * 1_000_000 / sampleRate
                        if (stopping) {
                            encoder.queueInputBuffer(index, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val read = record.read(pcm, 0, minOf(pcm.size, buffer.capacity()))
                            if (read < 0 && detector != null && framesRead > 0) {
                                // The call's audio went away: the caller hung up.
                                endReason = EndReason.CallEnded
                                stopping = true
                                encoder.queueInputBuffer(index, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                if (read < 0) error("Reading call audio failed ($read)")
                                buffer.clear()
                                buffer.put(pcm, 0, read)
                                val level = measure(pcm, read)
                                encoder.queueInputBuffer(index, 0, read, pts, 0)
                                val frames = read / (BYTES_PER_SAMPLE * channels)
                                framesRead += frames
                                val over = detector?.feed(level, frames * 1000L / sampleRate)
                                if (over != null) {
                                    endReason = over
                                    stopping = true
                                }
                            }
                        }
                    }
                }
                val out = encoder.dequeueOutputBuffer(info, TIMEOUT_MICROS)
                when {
                    out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                    }

                    out >= 0 -> {
                        val data = encoder.getOutputBuffer(out)!!
                        val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (track >= 0 && info.size > 0 && !isConfig) muxer.writeSampleData(track, data, info)
                        encoder.releaseOutputBuffer(out, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
            }
            if (track >= 0) muxer.stop() else error("No audio was encoded")
        } catch (e: Throwable) {
            failure = e
            DaemonLog.error("Recording $id failed", e)
        } finally {
            runCatching { record.stop() }
            record.release()
            runCatching { encoder.stop() }
            encoder.release()
            runCatching { muxer.release() }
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
    private fun openRecord(): AudioRecord {
        var lastError: Throwable? = null
        for (mask in channelMasks) {
            val record = runCatching { buildRecord(mask) }.onFailure { lastError = it }.getOrNull() ?: continue
            if (record.state == AudioRecord.STATE_INITIALIZED) return record
            record.release()
        }
        throw CallAudioUnavailable(lastError)
    }

    @SuppressLint("MissingPermission")
    private fun buildRecord(channelMask: Int): AudioRecord {
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, channelMask, AudioFormat.ENCODING_PCM_16BIT)
        val bufferSize = maxOf(minBuffer * BUFFER_MULTIPLIER, CHUNK_BYTES * 2)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AudioRecord.Builder()
                .setContext(ShellEnvironment.context)
                .setAudioSource(source)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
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
                SAMPLE_RATE,
                channelMask,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        }
    }

    private companion object {
        const val SAMPLE_RATE = 48_000
        const val BIT_RATE_PER_CHANNEL = 48_000
        const val BYTES_PER_SAMPLE = 2
        const val CHUNK_BYTES = 4096
        const val BUFFER_MULTIPLIER = 8
        const val TIMEOUT_MICROS = 10_000L
        const val STOP_TIMEOUT_MILLIS = 10_000L
    }
}

/** The phone would not open the call audio. */
internal class CallAudioUnavailable(cause: Throwable?) : IllegalStateException("The call audio is not available", cause)

/** What the app is told about an error the daemon caught. */
internal fun Throwable.toFault(): Fault = if (this is CallAudioUnavailable) Fault.AudioUnavailable else Fault.Failed
