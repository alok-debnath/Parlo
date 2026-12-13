package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.core.recording.ResumeAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecorderRouteTest {
    private val plain = SetupFacts()

    @Test
    fun `root wins whenever the phone looks rooted`() {
        val facts = plain.copy(root = RootState.Present, shizuku = ShizukuState.Ready)
        assertEquals(RecorderRoute.Root, recommendedRoute(facts))
        assertEquals(RecorderRoute.Root, recommendedRoute(facts.copy(root = RootState.Granted)))
    }

    @Test
    fun `denied root falls back to the next best`() {
        val facts = plain.copy(root = RootState.Denied, shizuku = ShizukuState.NotRunning)
        assertEquals(RecorderRoute.Shizuku, recommendedRoute(facts))
    }

    @Test
    fun `shizuku is recommended once installed, not before`() {
        assertEquals(RecorderRoute.Shizuku, recommendedRoute(plain.copy(shizuku = ShizukuState.NotRunning)))
        assertEquals(RecorderRoute.WirelessDebugging, recommendedRoute(plain))
        assertEquals(RecorderRoute.WirelessDebugging, recommendedRoute(plain.copy(shizuku = ShizukuState.TooOld)))
    }

    @Test
    fun `a computer when wireless debugging does not exist`() {
        assertEquals(RecorderRoute.Computer, recommendedRoute(plain.copy(wirelessDebuggingSupported = false)))
    }

    @Test
    fun `options come in order with reasons for what can't be used`() {
        val options = routeOptions(plain.copy(wirelessDebuggingSupported = false))
        assertEquals(RecorderRoute.entries, options.map { it.route })
        assertEquals(Unavailable.NoRoot, options[0].unavailable)
        assertNull(options[1].unavailable)
        assertEquals(Unavailable.AndroidTooOld, options[2].unavailable)
        assertNull(options[3].unavailable)
        assertEquals(listOf(RecorderRoute.Computer), options.filter { it.recommended }.map { it.route })
    }

    @Test
    fun `first undone step is current, later done steps stay ticked`() {
        // Paired earlier, but wireless debugging is off again after a restart.
        val facts = plain.copy(developerOptionsOn = true, paired = true)
        val progress = setupProgress(RecorderRoute.WirelessDebugging, facts)
        assertEquals(
            listOf(StepStatus.Done, StepStatus.Current, StepStatus.Done, StepStatus.Upcoming),
            progress.map { it.status },
        )
    }

    @Test
    fun `steps advance as the phone changes`() {
        var facts = plain
        val route = RecorderRoute.Shizuku
        assertEquals(SetupStep.InstallShizuku, (setupPhase(route, facts) as SetupPhase.Steps).current)
        facts = facts.copy(shizuku = ShizukuState.NotRunning)
        assertEquals(SetupStep.StartShizuku, (setupPhase(route, facts) as SetupPhase.Steps).current)
        facts = facts.copy(shizuku = ShizukuState.NoPermission)
        assertEquals(SetupStep.AllowShizuku, (setupPhase(route, facts) as SetupPhase.Steps).current)
        facts = facts.copy(shizuku = ShizukuState.Ready)
        assertEquals(SetupStep.StartRecorder, (setupPhase(route, facts) as SetupPhase.Steps).current)
        assertEquals(SetupPhase.Ready(route), setupPhase(route, facts.copy(running = true)))
    }

    @Test
    fun `no route means choosing one`() {
        assertEquals(SetupPhase.ChooseRoute, setupPhase(null, plain.copy(running = true)))
    }

    @Test
    fun `computer route waits for the command, with no start step`() {
        val facts = plain.copy(developerOptionsOn = true, usbDebuggingOn = true)
        assertEquals(SetupStep.RunFromComputer, (setupPhase(RecorderRoute.Computer, facts) as SetupPhase.Steps).current)
    }

    @Test
    fun `auto start only on the last step, never after a failure or a stop`() {
        val atStart = setupPhase(RecorderRoute.Root, plain.copy(root = RootState.Granted))
        assertTrue(shouldAutoStart(atStart, stoppedByUser = false, starting = false, failed = false))
        assertFalse(shouldAutoStart(atStart, stoppedByUser = true, starting = false, failed = false))
        assertFalse(shouldAutoStart(atStart, stoppedByUser = false, starting = true, failed = false))
        assertFalse(shouldAutoStart(atStart, stoppedByUser = false, starting = false, failed = true))
        val earlier = setupPhase(RecorderRoute.Root, plain.copy(root = RootState.Present))
        assertFalse(shouldAutoStart(earlier, stoppedByUser = false, starting = false, failed = false))
    }

    @Test
    fun `paused notice next step per route`() {
        assertEquals(ResumeAction.StartsItself, resumeAction(RecorderRoute.Root, shizukuRunning = false))
        assertEquals(ResumeAction.StartsItself, resumeAction(RecorderRoute.Shizuku, shizukuRunning = true))
        assertEquals(ResumeAction.OpenSetup, resumeAction(RecorderRoute.Shizuku, shizukuRunning = false))
        assertEquals(ResumeAction.TurnOn, resumeAction(RecorderRoute.WirelessDebugging, shizukuRunning = false))
        assertEquals(ResumeAction.OpenSetup, resumeAction(RecorderRoute.Computer, shizukuRunning = false))
    }

    @Test
    fun `only root and shizuku restart by themselves`() {
        assertEquals(
            listOf(RecorderRoute.Root, RecorderRoute.Shizuku),
            RecorderRoute.entries.filter { it.startsByItself() },
        )
    }
}
