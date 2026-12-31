package io.github.alokdebnath.parlo.recorder.daemon

import java.io.InputStream

/** MPEG-4 AAC-LC, one raw access unit per frame, no CRC. */
internal data class Adts(val rate: Int, val channels: Int) {
    private val index = rates.indexOf(rate)

    init {
        require(index >= 0 && channels in 1..2)
    }

    val config: ByteArray get() = byteArrayOf(
        (0x10 or (index shr 1)).toByte(),
        ((index shl 7) or (channels shl 3)).toByte(),
    )

    fun header(target: ByteArray, size: Int) {
        require(size in 1..MAX_PAYLOAD)
        val length = size + HEADER
        target[0] = 0xff.toByte()
        target[1] = 0xf1.toByte()
        target[2] = (0x40 or (index shl 2)).toByte()
        target[3] = ((channels shl 6) or (length shr 11)).toByte()
        target[4] = (length shr 3).toByte()
        target[5] = ((length shl 5) or 0x1f).toByte()
        target[6] = 0xfc.toByte()
    }

    companion object {
        const val HEADER = 7
        const val MAX_PAYLOAD = 8191 - HEADER
        private val rates =
            intArrayOf(96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000)

        /** Reuses the payload buffer. A partial final header or payload is never emitted. */
        fun read(input: InputStream, emit: (Adts, ByteArray, Int, Long) -> Unit): Long {
            val header = ByteArray(HEADER)
            val payload = ByteArray(MAX_PAYLOAD)
            var format: Adts? = null
            var frames = 0L
            while (input.fill(header, HEADER)) {
                val b = header[2].toInt() and 255
                val c = header[3].toInt() and 255
                require(header[0] == (-1).toByte() && header[1] == 0xf1.toByte() && b and 0xc3 == 0x40)
                require(c and 0x3c == 0 && header[6].toInt() and 3 == 0)
                val rate = requireNotNull(rates.getOrNull((b shr 2) and 15))
                val channels = c shr 6
                if (format == null) format = Adts(rate, channels)
                require(format.rate == rate && format.channels == channels)
                val size = (
                    ((c and 3) shl 11) or ((header[4].toInt() and 255) shl 3) or
                        ((header[5].toInt() and 255) shr 5)
                    ) - HEADER
                require(size in 1..MAX_PAYLOAD)
                if (!input.fill(payload, size)) break
                emit(format, payload, size, frames * 1024 * 1_000_000 / rate)
                frames++
            }
            return frames
        }

        private fun InputStream.fill(bytes: ByteArray, size: Int): Boolean {
            var offset = 0
            while (offset < size) {
                val n = read(bytes, offset, size - offset)
                if (n <= 0) return false
                offset += n
            }
            return true
        }
    }
}

internal fun gapFrames(millis: Long, rate: Int): Long = millis.coerceIn(0, 5_000) * rate / 1000

internal fun reopenDelay(attempt: Int): Long? = if (attempt in 0..2) 150L shl attempt else null
