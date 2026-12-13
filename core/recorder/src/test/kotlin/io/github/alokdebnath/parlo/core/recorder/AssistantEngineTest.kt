package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.CallAudio
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.Greeting
import io.github.alokdebnath.parlo.core.model.GreetingChoice
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.model.VoiceMessage
import io.github.alokdebnath.parlo.core.telecom.CallsState
import io.github.alokdebnath.parlo.recorder.daemon.AnswerPhase
import io.github.alokdebnath.parlo.recorder.daemon.AnswerRequest
import io.github.alokdebnath.parlo.recorder.daemon.AnswerStatus
import io.github.alokdebnath.parlo.recorder.daemon.EndReason
import io.github.alokdebnath.parlo.recorder.daemon.StopResult
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AssistantEngineTest {
    @get:Rule val folder = TemporaryFolder()

    private class FakeCalls : AssistantCalls {
        override val state = MutableStateFlow(CallsState())
        val answered = mutableListOf<String>()
        val hungUp = mutableListOf<String>()
        val muteHistory = mutableListOf<Boolean>()
        var muteWorks = true

        override fun answer(id: String) {
            answered += id
            update(id, CallState.Active)
        }

        override fun hangUp(id: String) {
            hungUp += id
            update(id, CallState.Disconnected)
        }

        override fun setMuted(muted: Boolean) {
            muteHistory += muted
            if (muteWorks) state.value = state.value.copy(audio = CallAudio(muted = muted))
        }

        fun update(id: String, to: CallState) {
            state.value =
                state.value.copy(calls = state.value.calls.map { if (it.id == id) it.copy(state = to) else it })
        }

        fun ring(id: String = "call-1", number: String = "+911234567890") {
            val call = OngoingCall(
                id, number, NumberPresentation.Allowed, CallState.Ringing, CallDirection.Incoming, null,
                emptySet(), false, emptyList(), null, null, null, null, false,
            )
            state.value = state.value.copy(calls = state.value.calls + call)
        }
    }

    private class FakeDaemon(var speechMillis: Long = 3_000, var up: Boolean = true, val donePolls: Int = 3) :
        AssistantDaemon {
        val started = mutableListOf<AnswerRequest>()
        var stops = 0
        val discarded = mutableListOf<String>()
        private var polls = 0

        override suspend fun ensureRunning() = up

        override suspend fun start(request: AnswerRequest): String? {
            started += request
            polls = 0
            return null
        }

        override suspend fun status(): AnswerStatus {
            polls++
            val id = started.lastOrNull()?.id.orEmpty()
            val phase = if (polls < donePolls) AnswerPhase.Recording else AnswerPhase.Done
            return AnswerStatus(id, phase, 5_000, speechMillis, 9_000, EndReason.Silence, "")
        }

        override suspend fun stop(): StopResult {
            stops++
            return StopResult(true, started.lastOrNull()?.id.orEmpty(), 100, 5_000, 9_000, "")
        }

        override suspend fun fetch(id: String, target: File): Boolean {
            target.writeText("audio")
            return true
        }

        override suspend fun discard(id: String) {
            discarded += id
        }

        override suspend fun leftovers() = emptyList<String>()
    }

    private val saved = mutableListOf<VoiceMessage>()
    private var contact = false
    private val greetingsLoaded = mutableListOf<Greeting>()

    private class Rig(val engine: AssistantEngine, val service: CoroutineScope)

    private fun TestScope.rig(
        calls: FakeCalls,
        daemon: FakeDaemon,
        settings: CallAssistantSettings = CallAssistantSettings(enabled = true, ringSeconds = 5),
    ): Rig {
        val sessions = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val service = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val engine = AssistantEngine(
            calls = calls,
            daemon = daemon,
            settings = flowOf(settings),
            greeting = {
                greetingsLoaded += it
                ByteArray(0)
            },
            callerInfo = { CallerInfo(it, if (contact) 1L else null, null, null, null) },
            saveMessage = {
                saved += it
                saved.size.toLong()
            },
            knownPaths = { emptySet() },
            directory = folder.newFolder(),
            sessionScope = sessions,
            now = { testScheduler.currentTime },
        )
        engine.attach(service)
        return Rig(engine, service)
    }

    @Test
    fun `answers after the ring time, takes the message and hangs up`() = runTest {
        val calls = FakeCalls()
        val daemon = FakeDaemon()
        val rig = rig(calls, daemon)
        calls.ring()
        advanceTimeBy(4_000)
        assertTrue(calls.answered.isEmpty())
        advanceUntilIdle()
        assertEquals(listOf("call-1"), calls.answered)
        assertEquals(1, daemon.started.size)
        assertEquals(1, saved.size)
        assertEquals(listOf("call-1"), calls.hungUp)
        assertEquals(listOf(true, false), calls.muteHistory)
        assertNotNull(rig.engine.lastResult.value?.messageId)
        assertNull(rig.engine.active.value)
    }

    @Test
    fun `the answering call going active does not cancel the session`() = runTest {
        val calls = FakeCalls()
        val rig = rig(calls, FakeDaemon())
        calls.ring()
        advanceUntilIdle()
        // Regression: the ring timer's own job used to be cancelled when the call went active.
        assertEquals(1, saved.size)
        assertNull(rig.engine.lastError.value)
    }

    @Test
    fun `a message is still saved when the service scope is cancelled mid call`() = runTest {
        val calls = FakeCalls()
        val rig = rig(calls, FakeDaemon())
        calls.ring()
        advanceTimeBy(5_100)
        rig.service.cancel()
        advanceUntilIdle()
        assertEquals(1, saved.size)
    }

    @Test
    fun `does nothing when the user answers first`() = runTest {
        val calls = FakeCalls()
        rig(calls, FakeDaemon())
        calls.ring()
        advanceTimeBy(3_000)
        calls.update("call-1", CallState.Active)
        advanceUntilIdle()
        assertTrue(calls.answered.isEmpty())
        assertTrue(calls.muteHistory.isEmpty())
    }

    @Test
    fun `leaves contacts ringing`() = runTest {
        val calls = FakeCalls()
        contact = true
        rig(calls, FakeDaemon())
        calls.ring()
        advanceUntilIdle()
        assertTrue(calls.answered.isEmpty())
    }

    @Test
    fun `an unknown caller hears the separate greeting`() = runTest {
        val calls = FakeCalls()
        val settings = separateGreetings()
        rig(calls, FakeDaemon(), settings)
        calls.ring()
        advanceUntilIdle()
        assertEquals(1, saved.size)
        assertTrue(greetingsLoaded.isNotEmpty())
        assertTrue(greetingsLoaded.all { it == settings.unknownGreeting })
    }

    @Test
    fun `a contact hears the standard greeting when contacts are answered`() = runTest {
        val calls = FakeCalls()
        contact = true
        val settings = separateGreetings().copy(skipContacts = false)
        rig(calls, FakeDaemon(), settings)
        calls.ring()
        advanceUntilIdle()
        assertEquals(1, saved.size)
        assertTrue(greetingsLoaded.isNotEmpty())
        assertTrue(greetingsLoaded.all { it == settings.greeting })
    }

    private fun separateGreetings() = CallAssistantSettings(
        enabled = true,
        ringSeconds = 5,
        greeting = Greeting(GreetingChoice.Spoken, text = "known"),
        separateUnknownGreeting = true,
        unknownGreeting = Greeting(GreetingChoice.ToneOnly),
    )

    @Test
    fun `disabled assistant never answers`() = runTest {
        val calls = FakeCalls()
        rig(calls, FakeDaemon(), CallAssistantSettings(enabled = false))
        calls.ring()
        advanceUntilIdle()
        assertTrue(calls.answered.isEmpty())
    }

    @Test
    fun `call keeps ringing when the recorder is down`() = runTest {
        val calls = FakeCalls()
        val rig = rig(calls, FakeDaemon(up = false))
        calls.ring()
        advanceUntilIdle()
        assertTrue(calls.answered.isEmpty())
        assertEquals("The recorder is not running", rig.engine.lastError.value)
    }

    @Test
    fun `hangs up instead of letting the caller hear the room when mute fails`() = runTest {
        val calls = FakeCalls().apply { muteWorks = false }
        val daemon = FakeDaemon()
        val rig = rig(calls, daemon)
        calls.ring()
        advanceUntilIdle()
        assertTrue(daemon.started.isEmpty())
        assertEquals(listOf("call-1"), calls.hungUp)
        assertEquals("The microphone could not be muted", rig.engine.lastError.value)
    }

    @Test
    fun `a message with no speech is discarded but the call is still ended`() = runTest {
        val calls = FakeCalls()
        val daemon = FakeDaemon(speechMillis = 0)
        val rig = rig(calls, daemon)
        calls.ring()
        advanceUntilIdle()
        assertTrue(saved.isEmpty())
        assertEquals(1, daemon.discarded.size)
        assertEquals(listOf("call-1"), calls.hungUp)
        assertNull(rig.engine.lastResult.value?.messageId)
    }

    @Test
    fun `send to assistant answers at once and respects call waiting`() = runTest {
        val calls = FakeCalls()
        val rig = rig(calls, FakeDaemon(), CallAssistantSettings(enabled = false))
        calls.ring()
        rig.engine.sendToAssistant("call-1")
        advanceUntilIdle()
        assertEquals(1, saved.size)

        val busy = FakeCalls()
        val second = rig(busy, FakeDaemon())
        busy.ring("a")
        busy.update("a", CallState.Active)
        busy.ring("b")
        second.engine.sendToAssistant("b")
        advanceUntilIdle()
        assertTrue(busy.answered.isEmpty())
    }

    @Test
    fun `taking over keeps the call, saves nothing and unmutes`() = runTest {
        val calls = FakeCalls()
        val daemon = FakeDaemon(donePolls = 100)
        val rig = rig(calls, daemon)
        calls.ring()
        rig.engine.sendToAssistant("call-1")
        advanceTimeBy(1_200)
        assertTrue(rig.engine.isHandling("call-1"))
        rig.engine.takeOver("call-1")
        advanceUntilIdle()
        assertTrue(calls.hungUp.isEmpty())
        assertTrue(saved.isEmpty())
        assertEquals(false, calls.muteHistory.last())
        assertFalse(rig.engine.isHandling("call-1"))
        assertEquals(1, daemon.stops)
        assertNull(rig.engine.lastResult.value)
    }
}
