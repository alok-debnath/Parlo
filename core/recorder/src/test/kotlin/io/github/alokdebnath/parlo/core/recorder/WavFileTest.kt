package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.recorder.daemon.PcmAudio
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Test

class WavFileTest {
    @Test
    fun headerIsAcceptedByTheDaemonParser() {
        val rate = GreetingRecorder.SAMPLE_RATE
        val samples = ShortArray(rate) { (it % 100).toShort() }
        val data = ByteArray(samples.size * 2) { i ->
            if (i % 2 ==
                0
            ) {
                (samples[i / 2].toInt() and 0xFF).toByte()
            } else {
                0
            }
        }
        val wav = WavFile.header(rate, 1, data.size) + data

        val audio = PcmAudio.parseWav(wav)!!
        assertEquals(rate, audio.sampleRate)
        assertEquals(1, audio.channels)
        assertEquals(rate, audio.frames)
        assertEquals(1_000L, audio.durationMillis)
        assertEquals(99, audio.samples[99].toInt())
    }

    @Test
    fun headerFieldsAreLittleEndian() {
        val header = WavFile.header(48_000, 1, 96_000)
        assertEquals(WavFile.HEADER_BYTES, header.size)
        assertEquals(96_000 + 36, header.leInt(4))
        assertEquals(48_000, header.leInt(24))
        assertEquals(96_000, header.leInt(28))
        assertEquals(96_000, header.leInt(40))
    }

    @Test
    fun durationFormatsAsMinutesAndSeconds() {
        assertEquals("0:07", VoiceMessageNotifier.formatDuration(7.seconds))
        assertEquals("1:05", VoiceMessageNotifier.formatDuration(65.seconds))
    }

    private fun ByteArray.leInt(at: Int) = (0..3).sumOf { (this[at + it].toInt() and 0xFF) shl (8 * it) }
}
