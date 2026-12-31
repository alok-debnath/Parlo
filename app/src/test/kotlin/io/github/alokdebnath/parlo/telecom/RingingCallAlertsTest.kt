package io.github.alokdebnath.parlo.telecom

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RingingCallAlertsTest {
    @Test
    fun `a new call alerts, locked or not`() {
        assertTrue(ringingCallAlerts(screenVisible = false, seen = false, inUse = false))
        assertTrue(ringingCallAlerts(screenVisible = false, seen = false, inUse = true))
    }

    @Test
    fun `a call on the call screen stays quiet`() {
        assertFalse(ringingCallAlerts(screenVisible = true, seen = true, inUse = true))
        assertFalse(ringingCallAlerts(screenVisible = true, seen = true, inUse = false))
    }

    @Test
    fun `leaving the call screen on a locked phone does not bring it back`() {
        assertFalse(ringingCallAlerts(screenVisible = false, seen = true, inUse = false))
    }

    @Test
    fun `a call left ringing pops up once the phone is unlocked`() {
        assertTrue(ringingCallAlerts(screenVisible = false, seen = true, inUse = true))
    }
}
