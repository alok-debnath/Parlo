package io.github.alokdebnath.parlo.core.recorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarrierVoicemailTest {
    private fun active(timer: Int) = ForwardingState.Active("+10000", timer)

    @Test
    fun `carrier wins when its timer is not clearly longer than the ring time`() {
        assertTrue(CarrierVoicemail.carrierWins(timerSeconds = 20, ringSeconds = 20))
        assertTrue(CarrierVoicemail.carrierWins(timerSeconds = 20, ringSeconds = 17))
        assertFalse(CarrierVoicemail.carrierWins(timerSeconds = 20, ringSeconds = 16))
    }

    @Test
    fun `nothing to do unless forwarding is active and wins`() {
        assertEquals(CarrierAdvice.Fine, CarrierVoicemail.advise(ForwardingState.NotActive, 20))
        assertEquals(CarrierAdvice.Fine, CarrierVoicemail.advise(ForwardingState.Unsupported, 20))
        assertEquals(CarrierAdvice.Fine, CarrierVoicemail.advise(ForwardingState.Unavailable, 20))
        assertEquals(CarrierAdvice.Fine, CarrierVoicemail.advise(active(30), 20))
    }

    @Test
    fun `raises the timer to 30 when that leaves room`() {
        assertEquals(CarrierAdvice.RaiseTimer(30), CarrierVoicemail.advise(active(20), 20))
        assertEquals(CarrierAdvice.RaiseTimer(30), CarrierVoicemail.advise(active(10), 26))
    }

    @Test
    fun `lowers the ring time when the timer cannot go high enough`() {
        assertEquals(CarrierAdvice.LowerRing(25), CarrierVoicemail.advise(active(30), 30))
        assertEquals(CarrierAdvice.LowerRing(25), CarrierVoicemail.advise(active(30), 40))
    }

    @Test
    fun `turns forwarding off when no ring time can beat the timer`() {
        assertEquals(CarrierAdvice.TurnOff, CarrierVoicemail.advise(active(5), 30))
        assertEquals(CarrierAdvice.TurnOff, CarrierVoicemail.advise(active(5), 40))
    }
}
