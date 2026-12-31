package io.github.alokdebnath.parlo.recorder.daemon

import java.io.ByteArrayInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AdtsTest {
    private val stereo = Adts(48000, 2)

    private fun frame(format: Adts = stereo, size: Int = 10): ByteArray =
        ByteArray(Adts.HEADER + size) { it.toByte() }.also { format.header(it, size) }

    private fun count(data: ByteArray) = Adts.read(data.inputStream()) { _, _, _, _ -> }

    @Test
    fun `known AAC LC stereo header and decoder configuration`() {
        assertArrayEquals(byteArrayOf(-1, -15, 76, -128, 2, 63, -4), frame().copyOf(7))
        assertArrayEquals(byteArrayOf(0x11, 0x90.toByte()), stereo.config)
        assertArrayEquals(byteArrayOf(0x12, 0x08), Adts(44100, 1).config)
        assertArrayEquals(byteArrayOf(0x14, 0x08), Adts(16000, 1).config)
    }

    @Test
    fun `short reads preserve exact payload for all rates channels and size boundaries`() {
        for (rate in listOf(48000, 44100, 16000)) {
            for (channels in 1..2) {
                val format = Adts(rate, channels)
                for (size in listOf(1, 7, 2041, 4096, Adts.MAX_PAYLOAD)) {
                    val bytes = frame(format, size)
                    val short = object : ByteArrayInputStream(bytes) {
                        override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(len, 3))
                    }
                    val n = Adts.read(short) { actual, payload, length, pts ->
                        assertEquals(format, actual)
                        assertArrayEquals(bytes.copyOfRange(7, bytes.size), payload.copyOf(length))
                        assertEquals(0L, pts)
                    }
                    assertEquals(1L, n)
                }
            }
        }
    }

    @Test
    fun `every truncated suffix drops only the incomplete frame`() {
        val bytes = frame() + frame() + frame()
        for (end in 0..bytes.size) assertEquals(end / 17L, count(bytes.copyOf(end)))
    }

    @Test
    fun `timestamps use cumulative sample counts without rounding drift`() {
        val bytes = frame(Adts(44100, 1))
        var index = 0L
        Adts.read(ByteArray(bytes.size * 1000) { bytes[it % bytes.size] }.inputStream()) { _, _, _, pts ->
            assertEquals(index++ * 1024 * 1000000 / 44100, pts)
        }
        assertEquals(1000L, index)
    }

    @Test
    fun `bad sync invalid length and changed format fail closed`() {
        for (bad in listOf(
            frame().apply { this[0] = 0 },
            frame().apply { this[4] = 0 },
            frame().apply { this[2] = 0x7c },
            frame() + frame(Adts(44100, 1)),
        )) {
            assertThrows(IllegalArgumentException::class.java) { count(bad) }
        }
        assertThrows(IllegalArgumentException::class.java) { frame(size = 0) }
        assertThrows(IllegalArgumentException::class.java) { frame(size = Adts.MAX_PAYLOAD + 1) }
    }

    @Test
    fun `gap is measured in frames per channel and capped for stalled drivers`() {
        assertEquals(0L, gapFrames(-1, 44100))
        assertEquals(6615L, gapFrames(150, 44100))
        assertEquals(240000L, gapFrames(Long.MAX_VALUE, 48000))
    }

    @Test
    fun `dead audio source retries have a finite budget`() {
        assertEquals(listOf(150L, 300L, 600L, null, null), (0..4).map(::reopenDelay))
    }
}
