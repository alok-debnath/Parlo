package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import io.github.alokdebnath.parlo.core.model.OngoingCall
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantRulesTest {
    private val on = CallAssistantSettings(enabled = true)

    private fun call(
        state: CallState = CallState.Ringing,
        direction: CallDirection = CallDirection.Incoming,
        emergency: Boolean = false,
    ) = OngoingCall(
        id = "call-1",
        number = "+911234567890",
        presentation = NumberPresentation.Allowed,
        state = state,
        direction = direction,
        connectedAtMillis = null,
        capabilities = emptySet(),
        isConference = false,
        childIds = emptyList(),
        parentId = null,
        account = null,
        postDialWait = null,
        disconnectReason = null,
        isEmergency = emergency,
    )

    @Test
    fun `answers a ringing unknown caller when enabled`() {
        assertTrue(AssistantRules.shouldAnswer(on, call(), callerIsContact = false, otherLiveCalls = false))
    }

    @Test
    fun `does nothing when disabled`() {
        assertFalse(AssistantRules.shouldAnswer(on.copy(enabled = false), call(), false, false))
    }

    @Test
    fun `skips contacts only when asked to`() {
        assertFalse(AssistantRules.shouldAnswer(on.copy(skipContacts = true), call(), true, false))
        assertTrue(AssistantRules.shouldAnswer(on.copy(skipContacts = false), call(), true, false))
    }

    @Test
    fun `never takes outgoing, answered, emergency or call waiting calls`() {
        assertFalse(AssistantRules.isAnswerable(call(direction = CallDirection.Outgoing), false))
        assertFalse(AssistantRules.isAnswerable(call(state = CallState.Active), false))
        assertFalse(AssistantRules.isAnswerable(call(emergency = true), false))
        assertFalse(AssistantRules.isAnswerable(call(), otherLiveCalls = true))
    }

    @Test
    fun `keeps only messages with speech`() {
        assertTrue(AssistantRules.keepMessage(2_000, fileOk = true))
        assertFalse(AssistantRules.keepMessage(100, fileOk = true))
        assertFalse(AssistantRules.keepMessage(2_000, fileOk = false))
    }
}
