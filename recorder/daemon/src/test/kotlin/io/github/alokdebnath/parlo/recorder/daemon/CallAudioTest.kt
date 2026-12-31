package io.github.alokdebnath.parlo.recorder.daemon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CallAudioTest {
    @Test
    fun `tries both masks at each rate and stops at the first working configuration`() {
        val tried = mutableListOf<Pair<Int, Int>>()
        val rate = openCallAudio(listOf(2, 1)) { mask, hz ->
            tried += mask to hz
            check(mask == 1 && hz == 16_000)
            hz
        }
        assertEquals(16_000, rate)
        assertEquals(listOf(2 to 48000, 1 to 48000, 2 to 44100, 1 to 44100, 2 to 16000, 1 to 16000), tried)
    }

    @Test
    fun `permission failures are reported immediately`() {
        var attempts = 0
        val failure = assertThrows(CallAudioUnavailable::class.java) {
            openCallAudio<Unit>(listOf(2, 1)) { _, _ ->
                attempts++
                throw SecurityException()
            }
        }
        assertEquals(Fault.AudioUnavailable, failure.toFault())
        assertEquals(1, attempts)
    }
}
