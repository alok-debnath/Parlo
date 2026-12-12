package io.github.alokdebnath.parlo.recorder.daemon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionManagerTest {
    private class FakeCapture(override val id: String) : CaptureSession {
        var stops = 0
        override val elapsedMillis = 5L
        override val peakLevel = 9

        override fun stop(): StopResult {
            stops++
            return StopResult(true, id, 10, 20, 9, "")
        }
    }

    private class FakeAnswer(val id: String) : AnswerSession {
        var stops = 0
        override var isActive = true

        override fun status() = AnswerStatus.IDLE.copy(id = id, phase = AnswerPhase.Recording)

        override fun stop(): StopResult {
            stops++
            isActive = false
            return StopResult(true, id, 1, stops.toLong(), 0, "")
        }
    }

    private val captures = mutableListOf<FakeCapture>()
    private val answers = mutableListOf<FakeAnswer>()
    private var route: String? = null
    private val manager = SessionManager(
        openCapture = { FakeCapture(it).also(captures::add) },
        openAnswer = { FakeAnswer(it.id).also(answers::add) },
        routeProblem = { route },
    )

    private fun request(id: String = "vm_1", max: Int = 60_000) = AnswerRequest(id, max, 4_000, 0, ByteArray(0))

    @Test
    fun `answer is refused while a call is being recorded`() {
        assertNull(manager.start("call_1"))
        assertEquals("Already recording", manager.answer(request()))
        assertTrue(answers.isEmpty())
    }

    @Test
    fun `recording is refused while a message is being taken`() {
        assertNull(manager.answer(request()))
        assertEquals("Already taking a message", manager.start("call_1"))
        assertEquals("Already recording", manager.answer(request("vm_2")))
    }

    @Test
    fun `second stop returns the message result again`() {
        assertNull(manager.answer(request()))
        val first = manager.stop()
        val second = manager.stop()
        assertTrue(first.ok)
        assertEquals("vm_1", second.id)
        assertEquals(2, answers.single().stops)
        assertFalse(manager.isBusy)
    }

    @Test
    fun `stopping a recording frees the slot and a second stop says not recording`() {
        assertNull(manager.start("call_1"))
        assertTrue(manager.isBusy)
        assertTrue(manager.stop().ok)
        assertFalse(manager.stop().ok)
        assertEquals(1, captures.single().stops)
        assertNull(manager.start("call_2"))
    }

    @Test
    fun `a new recording clears the old message session`() {
        assertNull(manager.answer(request()))
        manager.stop()
        assertNull(manager.start("call_1"))
        assertEquals(AnswerStatus.IDLE, manager.answerStatus())
        assertEquals("call_1", manager.stop().id)
    }

    @Test
    fun `answer limits and route are checked`() {
        assertEquals("Bad message limits", manager.answer(request(max = 10)))
        assertEquals("Bad message limits", manager.answer(request(max = 3_600_000)))
        assertEquals("Bad recording id", manager.answer(request(id = "../x")))
        route = "no route"
        assertEquals("no route", manager.answer(request()))
        assertTrue(answers.isEmpty())
    }

    @Test
    fun `status shows the running recording`() {
        assertNull(manager.status().recordingId)
        manager.start("call_1")
        assertNotNull(manager.status().recordingId)
        assertEquals(AnswerPhase.Idle, manager.answerStatus().phase)
    }
}
