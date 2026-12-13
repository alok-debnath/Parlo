package io.github.alokdebnath.parlo.recorder.daemon

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerTest {
    private fun wav(rate: Int, channels: Int, samples: ShortArray, dataSize: Int = samples.size * 2): ByteArray {
        val out = ByteArrayOutputStream()
        fun int32(v: Int) = repeat(4) { out.write(v shr (8 * it) and 0xFF) }
        fun int16(v: Int) = repeat(2) { out.write(v shr (8 * it) and 0xFF) }
        out.write("RIFF".toByteArray())
        int32(36 + dataSize)
        out.write("WAVEfmt ".toByteArray())
        int32(16)
        int16(1)
        int16(channels)
        int32(rate)
        int32(rate * channels * 2)
        int16(channels * 2)
        int16(16)
        out.write("data".toByteArray())
        int32(dataSize)
        samples.forEach { int16(it.toInt()) }
        return out.toByteArray()
    }

    @Test
    fun `wav is parsed`() {
        val audio = PcmAudio.parseWav(wav(22_050, 1, shortArrayOf(1, -2, 300, -32768)))
        assertNotNull(audio)
        assertEquals(22_050, audio!!.sampleRate)
        assertEquals(4, audio.frames)
        assertArrayEquals(shortArrayOf(1, -2, 300, -32768), audio.samples)
    }

    @Test
    fun `stereo wav becomes mono by averaging`() {
        val audio = PcmAudio.parseWav(wav(16_000, 2, shortArrayOf(100, 300, -100, -300)))!!.toMono()
        assertEquals(1, audio.channels)
        assertArrayEquals(shortArrayOf(200, -200), audio.samples)
    }

    @Test
    fun `a streamed wav with a wrong data size reads to the end of the file`() {
        val audio = PcmAudio.parseWav(wav(8_000, 1, shortArrayOf(5, 6, 7), dataSize = Int.MAX_VALUE))
        assertEquals(3, audio!!.frames)
    }

    @Test
    fun `junk and unsupported wavs are refused`() {
        assertNull(PcmAudio.parseWav(ByteArray(0)))
        assertNull(PcmAudio.parseWav("not a wav file at all".toByteArray()))
        val eightBit = wav(8_000, 1, shortArrayOf(1, 2)).also { it[34] = 8 }
        assertNull(PcmAudio.parseWav(eightBit))
        assertNull(PcmAudio.parseWav(wav(8_000, 1, shortArrayOf()).copyOf(40)))
    }

    @Test
    fun `hostile wav headers are refused`() {
        val good = wav(16_000, 1, shortArrayOf(1, 2, 3, 4))
        fun patched(at: Int, value: Int) = good.copyOf().also {
            repeat(4) { i ->
                it[at + i] =
                    (value shr (8 * i)).toByte()
            }
        }
        // fmt chunk: sample rate at 24, chunk size at 16; data chunk size at 40.
        assertNull("rate 0", PcmAudio.parseWav(patched(24, 0)))
        assertNull("rate 1", PcmAudio.parseWav(patched(24, 1)))
        assertNull("rate too high", PcmAudio.parseWav(patched(24, 1_000_000)))
        assertNull("negative fmt size", PcmAudio.parseWav(patched(16, -1)))
        assertNull("huge fmt size", PcmAudio.parseWav(patched(16, Int.MAX_VALUE)))
        assertNull("negative data size", PcmAudio.parseWav(patched(40, -5)))
        assertNull("over a minute", PcmAudio.parseWav(wav(8_000, 1, ShortArray(8_000 * 61))))
        val dataFirst = ByteArray(0) + "RIFF".toByteArray() + ByteArray(4) + "WAVE".toByteArray() +
            "data".toByteArray() + byteArrayOf(4, 0, 0, 0, 1, 0, 2, 0) + good.copyOfRange(12, good.size)
        assertNull("data before fmt", PcmAudio.parseWav(dataFirst))
        assertNull("one byte", PcmAudio.parseWav(byteArrayOf(0)))
    }

    @Test
    fun `tone has the asked length and fades at the edges`() {
        val tone = PcmAudio.tone(48_000, 1_000, 450, 4_000)
        assertEquals(450L, tone.durationMillis)
        assertEquals(0, tone.samples.first().toInt())
        assertTrue(tone.samples.maxOf { it.toInt() } in 3_900..4_000)
    }

    @Test
    fun `message ends at its maximum length`() {
        val detector = MessageEndDetector(maxMillis = 1_000, silenceMillis = 5_000)
        var reason: EndReason? = null
        repeat(30) { if (reason == null) reason = detector.feed(5_000, 40) }
        assertEquals(EndReason.MaxLength, reason)
    }

    @Test
    fun `message ends after the caller speaks and goes quiet`() {
        val detector = MessageEndDetector(maxMillis = 60_000, silenceMillis = 1_000)
        repeat(10) { assertNull(detector.feed(5_000, 40)) }
        repeat(24) { assertNull(detector.feed(100, 40)) }
        assertEquals(EndReason.Silence, detector.feed(100, 40))
        assertEquals(400L, detector.speechMillis)
    }

    @Test
    fun `no speech and max length together report whichever comes first`() {
        val quiet = MessageEndDetector(maxMillis = 1_000, silenceMillis = 3_000, noSpeechMillis = 2_000)
        var reason: EndReason? = null
        repeat(40) { if (reason == null) reason = quiet.feed(10, 40) }
        assertEquals(EndReason.MaxLength, reason)
        val patient = MessageEndDetector(maxMillis = 60_000, silenceMillis = 3_000, noSpeechMillis = 1_000)
        reason = null
        repeat(40) { if (reason == null) reason = patient.feed(10, 40) }
        assertEquals(EndReason.NoSpeech, reason)
    }

    @Test
    fun `a noisy line is not taken for speech but a voice over it is`() {
        val detector = MessageEndDetector(maxMillis = 60_000, silenceMillis = 10_000, noSpeechMillis = 60_000)
        repeat(10) { detector.feed(150, 40) }
        repeat(20) { detector.feed(250, 40) }
        assertEquals(0L, detector.speechMillis)
        repeat(5) { detector.feed(3_000, 40) }
        assertEquals(200L, detector.speechMillis)
    }

    @Test
    fun `speech resets the silence timer`() {
        val detector = MessageEndDetector(maxMillis = 60_000, silenceMillis = 1_000)
        detector.feed(5_000, 40)
        repeat(20) { assertNull(detector.feed(0, 40)) }
        assertNull(detector.feed(5_000, 40))
        repeat(20) { assertNull(detector.feed(0, 40)) }
    }

    @Test
    fun `a caller who says nothing is dropped`() {
        val detector = MessageEndDetector(maxMillis = 60_000, silenceMillis = 3_000, noSpeechMillis = 2_000)
        var reason: EndReason? = null
        repeat(60) { if (reason == null) reason = detector.feed(10, 40) }
        assertEquals(EndReason.NoSpeech, reason)
        assertEquals(0L, detector.speechMillis)
    }

    @Test
    fun `answer request and status round trip`() {
        val request = AnswerRequest("vm_1", 60_000, 4_000, Protocol.ROUTE_CALL_SCREENING, byteArrayOf(1, 2, 3))
        val bytes = ByteArrayOutputStream().also { request.writeTo(DataOutputStream(it)) }.toByteArray()
        val read = AnswerRequest.readFrom(DataInputStream(ByteArrayInputStream(bytes)))
        assertEquals("vm_1", read.id)
        assertEquals(60_000, read.maxMillis)
        assertEquals(4_000, read.silenceMillis)
        assertEquals(Protocol.ROUTE_CALL_SCREENING, read.route)
        assertArrayEquals(byteArrayOf(1, 2, 3), read.greeting)

        val status =
            AnswerStatus("vm_1", AnswerPhase.Done, 12_000, 7_500, 20_000, EndReason.Silence, Fault.GreetingFailed)
        val out = ByteArrayOutputStream().also { status.writeTo(DataOutputStream(it)) }.toByteArray()
        assertEquals(status, AnswerStatus.readFrom(DataInputStream(ByteArrayInputStream(out))))
    }

    @Test
    fun `an oversized greeting is refused before it is read`() {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeUTF("x")
            writeInt(1000)
            writeInt(1000)
            writeByte(0)
            writeInt(Protocol.MAX_GREETING_BYTES + 1)
        }
        val failure = runCatching { AnswerRequest.readFrom(DataInputStream(ByteArrayInputStream(out.toByteArray()))) }
        assertTrue(failure.isFailure)
    }
}
