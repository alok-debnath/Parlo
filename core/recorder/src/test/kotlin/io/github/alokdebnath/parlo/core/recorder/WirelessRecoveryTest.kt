package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.core.recording.ResumeAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WirelessRecoveryTest {
    private val wd = RecorderRoute.WirelessDebugging
    private val computer = RecorderRoute.Computer

    @Test
    fun `restart by itself defaults on for wireless debugging and off for a computer`() {
        assertTrue(wantsSecureSettings(wd, null, supported = true, paired = true))
        assertFalse(wantsSecureSettings(computer, null, supported = true, paired = true))
        assertTrue(wantsSecureSettings(computer, true, supported = true, paired = true))
        assertFalse(wantsSecureSettings(wd, false, supported = true, paired = true))
    }

    @Test
    fun `the permission needs pairing and Android 11`() {
        assertFalse(wantsSecureSettings(wd, true, supported = true, paired = false))
        assertFalse(wantsSecureSettings(wd, true, supported = false, paired = true))
    }

    @Test
    fun `root and shizuku never hold the permission`() {
        for (route in listOf(RecorderRoute.Root, RecorderRoute.Shizuku, null)) {
            assertFalse(wantsSecureSettings(route, true, supported = true, paired = true))
        }
    }

    @Test
    fun `recovery needs the permission and USB debugging, so the window can close at once`() {
        assertTrue(selfRecovers(wants = true, holdsPermission = true, usbDebuggingOn = true))
        assertFalse(selfRecovers(wants = true, holdsPermission = true, usbDebuggingOn = false))
        assertFalse(selfRecovers(wants = true, holdsPermission = false, usbDebuggingOn = true))
        assertFalse(selfRecovers(wants = false, holdsPermission = true, usbDebuggingOn = true))
    }

    @Test
    fun `wireless recovery waits for Wi-Fi and never runs without it`() {
        assertEquals(RecoveryStep.Go, recoveryStep(selfRecovers = true, wifiConnected = true))
        assertEquals(RecoveryStep.WaitForWifi, recoveryStep(selfRecovers = true, wifiConnected = false))
        assertEquals(RecoveryStep.Unavailable, recoveryStep(selfRecovers = false, wifiConnected = true))
    }

    @Test
    fun `a window Parlo opened is closed by Parlo whatever the mode and whatever happened`() {
        assertEquals(WirelessDebuggingAfter.CloseItself, wirelessDebuggingAfter(true, keepRunning = true))
        assertEquals(WirelessDebuggingAfter.CloseItself, wirelessDebuggingAfter(true, keepRunning = false))
    }

    @Test
    fun `a window the user opened is closed through the recorder only in keep running`() {
        assertEquals(WirelessDebuggingAfter.OffThroughRecorder, wirelessDebuggingAfter(false, keepRunning = true))
        assertEquals(WirelessDebuggingAfter.LeaveOn, wirelessDebuggingAfter(false, keepRunning = false))
    }

    @Test
    fun `a leftover window is closed unless a start is under way or closing would end the recorder`() {
        assertTrue(isLeftoverWindow(true, launchInFlight = false, recorderRuns = false, usbDebuggingOn = false))
        assertTrue(isLeftoverWindow(true, launchInFlight = false, recorderRuns = true, usbDebuggingOn = true))
        assertFalse(isLeftoverWindow(true, launchInFlight = true, recorderRuns = false, usbDebuggingOn = true))
        assertFalse(isLeftoverWindow(true, launchInFlight = false, recorderRuns = true, usbDebuggingOn = false))
        assertFalse(isLeftoverWindow(false, launchInFlight = false, recorderRuns = false, usbDebuggingOn = true))
    }

    @Test
    fun `only timeouts and connection failures are retried`() {
        assertTrue(RecorderProblem.DaemonDidNotStart.worthRetrying())
        assertTrue(RecorderProblem.WirelessDebuggingOff.worthRetrying())
        for (problem in listOf(
            RecorderProblem.NotAuthorised,
            RecorderProblem.NeedsComputer,
            RecorderProblem.RootDenied,
        )) {
            assertFalse(problem.worthRetrying())
        }
        assertFalse(null.worthRetrying())
    }

    @Test
    fun `background recovery gives up after a few tries`() {
        assertEquals(listOf(true, true, true, false, false), (0..4).map(::shouldRetryRecovery))
    }

    @Test
    fun `a paired phone resumes by itself, otherwise today's notice`() {
        assertEquals(ResumeAction.StartsItself, resumeAction(wd, false, selfRecovers = true))
        assertEquals(ResumeAction.TurnOn, resumeAction(wd, false, selfRecovers = false))
        assertEquals(ResumeAction.StartsItself, resumeAction(computer, false, selfRecovers = true))
        assertEquals(ResumeAction.OpenSetup, resumeAction(computer, false, selfRecovers = false))
    }
}
