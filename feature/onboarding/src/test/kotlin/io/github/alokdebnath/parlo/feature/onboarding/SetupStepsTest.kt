package io.github.alokdebnath.parlo.feature.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupStepsTest {
    @Test
    fun `the full build ends on the call recording hint`() {
        assertEquals(SetupStep.Recording, setupSteps(offerRecording = true).last())
        assertEquals(6, setupSteps(offerRecording = true).size)
        assertEquals(SetupStep.MessagesApp, setupSteps(offerRecording = true)[2])
    }

    @Test
    fun `the play build has no call recording page`() {
        val steps = setupSteps(offerRecording = false)
        assertFalse(SetupStep.Recording in steps)
        assertEquals(SetupStep.Look, steps.last())
    }

    @Test
    fun `a fresh install sees the setup once`() {
        assertTrue(needsSetup(setupDone = false, isDefaultDialer = false))
        assertFalse(needsSetup(setupDone = true, isDefaultDialer = false))
    }

    @Test
    fun `an update where parlo already is the phone app skips it`() {
        assertFalse(needsSetup(setupDone = false, isDefaultDialer = true))
    }

    @Test
    fun `notifications are asked for from android 13`() {
        assertFalse(SetupPermission.Notifications in SetupPermission.on(32))
        assertTrue(SetupPermission.Notifications in SetupPermission.on(33))
        assertEquals(3, SetupPermission.on(29).size)
    }
}
