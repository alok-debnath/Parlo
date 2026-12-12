package io.github.alokdebnath.parlo.recorder.daemon

import kotlin.math.PI
import kotlin.math.sin

/** 16-bit PCM audio held in memory: what the greeting player plays. */
class PcmAudio(val sampleRate: Int, val channels: Int, val samples: ShortArray) {
    val frames: Int get() = samples.size / channels
    val durationMillis: Long get() = frames * 1000L / sampleRate

    /** The same audio as one channel: stereo is averaged. */
    fun toMono(): PcmAudio = if (channels == 1) {
        this
    } else {
        PcmAudio(sampleRate, 1, ShortArray(frames) { i -> ((samples[2 * i] + samples[2 * i + 1]) / 2).toShort() })
    }

    companion object {
        const val MIN_SAMPLE_RATE = 8_000
        const val MAX_SAMPLE_RATE = 96_000

        /** A greeting longer than this is refused; callers will not listen to more. */
        const val MAX_DURATION_MILLIS = 60_000L
        private const val HEADER_MIN = 12
        private const val PCM_FORMAT = 1
        private const val EXTENSIBLE_FORMAT = 0xFFFE
        private const val BITS = 16

        /**
         * Reads a RIFF/WAVE file of 16-bit PCM, mono or stereo. Android's text-to-speech writes
         * these. Returns null for anything else, so the caller can fall back to the beep.
         */
        fun parseWav(bytes: ByteArray): PcmAudio? {
            if (bytes.size < HEADER_MIN || !bytes.tagAt(0, "RIFF") || !bytes.tagAt(8, "WAVE")) return null
            var rate = 0
            var channels = 0
            var offset = HEADER_MIN
            while (offset + 8 <= bytes.size) {
                val size = bytes.int32(offset + 4)
                if (size < 0) return null
                val body = offset + 8
                if (bytes.tagAt(offset, "fmt ") && size >= 16 && body + 16 <= bytes.size) {
                    val format = bytes.int16(body)
                    channels = bytes.int16(body + 2)
                    rate = bytes.int32(body + 4)
                    val bits = bytes.int16(body + 14)
                    if ((format != PCM_FORMAT && format != EXTENSIBLE_FORMAT) || bits != BITS) return null
                } else if (bytes.tagAt(offset, "data")) {
                    if (channels !in 1..2 || rate !in MIN_SAMPLE_RATE..MAX_SAMPLE_RATE) return null
                    // A streamed WAV may carry a wrong or maximal size; trust the file's end.
                    val end = minOf(bytes.size.toLong(), body.toLong() + size).toInt()
                    val frames = (end - body) / (2 * channels)
                    if (frames <= 0 || frames * 1000L / rate > MAX_DURATION_MILLIS) return null
                    val samples = ShortArray(frames * channels) { i -> bytes.int16(body + i * 2).toShort() }
                    return PcmAudio(rate, channels, samples)
                }
                val next = body.toLong() + size + (size and 1)
                if (next >= bytes.size) return null
                offset = next.toInt()
            }
            return null
        }

        /** A sine tone with short fades so it does not click; [amplitude] is 0 to 32767. */
        fun tone(sampleRate: Int, frequencyHz: Int, millis: Int, amplitude: Int): PcmAudio {
            val frames = (sampleRate.toLong() * millis / 1000).toInt()
            val fade = minOf(frames / 2, sampleRate / 100)
            val samples = ShortArray(frames) { i ->
                val edge = minOf(i, frames - 1 - i)
                val gain = if (edge < fade) edge.toDouble() / fade else 1.0
                (sin(2 * PI * frequencyHz * i / sampleRate) * amplitude * gain).toInt().toShort()
            }
            return PcmAudio(sampleRate, 1, samples)
        }

        fun silence(sampleRate: Int, millis: Int) =
            PcmAudio(sampleRate, 1, ShortArray((sampleRate.toLong() * millis / 1000).toInt()))

        private fun ByteArray.tagAt(at: Int, tag: String) =
            at + 4 <= size && (0..3).all { this[at + it].toInt().toChar() == tag[it] }

        private fun ByteArray.int16(at: Int) = (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)

        private fun ByteArray.int32(at: Int) = int16(at) or (int16(at + 2) shl 16)
    }
}
