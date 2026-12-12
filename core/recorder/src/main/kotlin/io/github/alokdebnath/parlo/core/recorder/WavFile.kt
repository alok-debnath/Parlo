package io.github.alokdebnath.parlo.core.recorder

import java.io.RandomAccessFile

/** Writes the 44-byte header of a 16-bit PCM WAV file. */
object WavFile {
    const val HEADER_BYTES = 44
    private const val BITS = 16

    /** The header for [dataBytes] bytes of 16-bit PCM audio. */
    fun header(sampleRate: Int, channels: Int, dataBytes: Int): ByteArray {
        val byteRate = sampleRate * channels * BITS / 8
        return ByteArray(HEADER_BYTES).also { out ->
            out.tag(0, "RIFF")
            out.int32(4, dataBytes + HEADER_BYTES - 8)
            out.tag(8, "WAVE")
            out.tag(12, "fmt ")
            out.int32(16, 16)
            out.int16(20, 1)
            out.int16(22, channels)
            out.int32(24, sampleRate)
            out.int32(28, byteRate)
            out.int16(32, channels * BITS / 8)
            out.int16(34, BITS)
            out.tag(36, "data")
            out.int32(40, dataBytes)
        }
    }

    /** Rewrites the header of [file] once the final length of its audio is known. */
    fun finish(file: RandomAccessFile, sampleRate: Int, channels: Int, dataBytes: Int) {
        file.seek(0)
        file.write(header(sampleRate, channels, dataBytes))
    }

    private fun ByteArray.tag(at: Int, text: String) = text.forEachIndexed { i, c -> this[at + i] = c.code.toByte() }

    private fun ByteArray.int16(at: Int, value: Int) {
        this[at] = value.toByte()
        this[at + 1] = (value shr 8).toByte()
    }

    private fun ByteArray.int32(at: Int, value: Int) {
        int16(at, value)
        int16(at + 2, value shr 16)
    }
}
