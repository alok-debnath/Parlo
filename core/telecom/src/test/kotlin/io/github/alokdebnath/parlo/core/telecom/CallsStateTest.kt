package io.github.alokdebnath.parlo.core.telecom

import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import io.github.alokdebnath.parlo.core.model.OngoingCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallsStateTest {
    private fun call(id: String, state: CallState, parentId: String? = null, childIds: List<String> = emptyList()) =
        OngoingCall(
            id = id,
            number = "555$id",
            presentation = NumberPresentation.Allowed,
            state = state,
            direction = CallDirection.Incoming,
            connectedAtMillis = null,
            capabilities = emptySet(),
            isConference = childIds.isNotEmpty(),
            childIds = childIds,
            parentId = parentId,
            account = null,
            postDialWait = null,
            disconnectReason = null,
            isEmergency = false,
        )

    @Test
    fun ringingCallDuringActiveCallIsCallWaiting() {
        val state = CallsState(calls = listOf(call("1", CallState.Active), call("2", CallState.Ringing)))

        assertEquals("2", state.incoming?.id)
        assertEquals("1", state.foreground?.id)
        assertNull(state.held)
    }

    @Test
    fun heldCallSitsBehindForeground() {
        val state = CallsState(calls = listOf(call("1", CallState.Holding), call("2", CallState.Dialing)))

        assertEquals("2", state.foreground?.id)
        assertEquals("1", state.held?.id)
    }

    @Test
    fun conferenceChildrenAreNotTopLevel() {
        val state = CallsState(
            calls = listOf(
                call("c", CallState.Active, childIds = listOf("a", "b")),
                call("a", CallState.Active, parentId = "c"),
                call("b", CallState.Active, parentId = "c"),
            ),
        )

        assertEquals("c", state.foreground?.id)
        assertEquals(listOf("a", "b"), state.childrenOf(state.foreground!!).map { it.id })
    }

    @Test
    fun disconnectedCallsAreNotLive() {
        val state = CallsState(calls = listOf(call("1", CallState.Disconnected)))

        assertFalse(state.hasLiveCalls)
        assertNull(state.foreground)
        assertTrue(state.calls.isNotEmpty())
    }
}
