package io.github.alokdebnath.parlo.recorder.daemon

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionManagerTest {
    private class FakeCapture(override val id: String) : CaptureSession {
        var stops = 0
        val finishing = CountDownLatch(1)
        var release: CountDownLatch? = null
        override val elapsedMillis = 5L
        override val peakLevel = 9

        override fun stop(): StopResult {
            finishing.countDown()
            release?.await(5, TimeUnit.SECONDS)
            stops++
            return StopResult(true, id, 10, 20, 9, Fault.None)
        }
    }

    private class FakeAnswer(val id: String) : AnswerSession {
        var stops = 0
        override var isActive = true

        /** Held inside [stop], after it has begun, to line up a race. */
        var inStop: java.util.concurrent.CountDownLatch? = null
        val stopEntered = java.util.concurrent.CountDownLatch(1)
        var phase = AnswerPhase.Recording

        override fun status() = AnswerStatus.IDLE.copy(id = id, phase = phase)

        override fun stop(): StopResult {
            stopEntered.countDown()
            inStop?.await()
            stops++
            isActive = false
            return StopResult(true, id, 1, stops.toLong(), 0, Fault.None)
        }
    }

    private val captures = mutableListOf<FakeCapture>()
    private val answers = mutableListOf<FakeAnswer>()
    private var route = Fault.None
    private val manager = SessionManager(
        openCapture = { FakeCapture(it).also(captures::add) },
        openAnswer = { FakeAnswer(it.id).also(answers::add) },
        routeProblem = { route },
        setCallMuted = { muted ->
            mutes += muted
            true
        },
    )
    private val mutes = mutableListOf<Boolean>()

    private fun request(id: String = "vm_1", max: Int = 60_000) = AnswerRequest(id, max, 4_000, 0, ByteArray(0))

    @Test
    fun `answer is refused while a call is being recorded`() {
        assertEquals(Fault.None, manager.start("call_1"))
        assertEquals(Fault.Busy, manager.answer(request()))
        assertTrue(answers.isEmpty())
    }

    @Test
    fun `recording is refused while a message is being taken`() {
        assertEquals(Fault.None, manager.answer(request()))
        assertEquals(Fault.Busy, manager.start("call_1"))
        assertEquals(Fault.Busy, manager.answer(request("vm_2")))
    }

    @Test
    fun `second stop returns the message result again`() {
        assertEquals(Fault.None, manager.answer(request()))
        val first = manager.stop()
        val second = manager.stop()
        assertTrue(first.ok)
        assertEquals("vm_1", second.id)
        assertEquals(2, answers.single().stops)
        assertFalse(manager.isBusy)
    }

    @Test
    fun `stopping a recording frees the slot and a second stop says not recording`() {
        assertEquals(Fault.None, manager.start("call_1"))
        assertTrue(manager.isBusy)
        assertTrue(manager.stop().ok)
        assertFalse(manager.stop().ok)
        assertEquals(1, captures.single().stops)
        assertEquals(Fault.None, manager.start("call_2"))
    }

    @Test
    fun `a new recording clears the old message session`() {
        assertEquals(Fault.None, manager.answer(request()))
        manager.stop()
        assertEquals(Fault.None, manager.start("call_1"))
        assertEquals(AnswerStatus.IDLE, manager.answerStatus())
        assertEquals("call_1", manager.stop().id)
    }

    @Test
    fun `answer limits and route are checked`() {
        assertEquals(Fault.BadRequest, manager.answer(request(max = 10)))
        assertEquals(Fault.BadRequest, manager.answer(request(max = 3_600_000)))
        assertEquals(Fault.BadRequest, manager.answer(request(id = "../x")))
        route = Fault.NoPlayRoute
        assertEquals(Fault.NoPlayRoute, manager.answer(request()))
        assertTrue(answers.isEmpty())
    }

    @Test
    fun `status shows the running recording`() {
        assertNull(manager.status().recordingId)
        manager.start("call_1")
        assertNotNull(manager.status().recordingId)
        assertEquals(AnswerPhase.Idle, manager.answerStatus().phase)
    }

    @Test
    fun `a capture that cannot open is reported as a fault`() {
        val failing = SessionManager(
            openCapture = { throw CallAudioUnavailable(null) },
            openAnswer = { throw IllegalStateException("no") },
        )
        assertEquals(Fault.AudioUnavailable, failing.start("call_1"))
        assertEquals(Fault.Failed, failing.answer(request()))
        assertFalse(failing.isBusy)
    }

    @Test
    fun `a handover is refused while a session runs`() {
        manager.start("call_1")
        assertEquals(Fault.Busy, manager.beginHandoff())
        assertEquals(Fault.Busy, manager.start("call_2"))
    }

    @Test
    fun `once a handover is claimed no session may begin`() {
        assertEquals(Fault.None, manager.beginHandoff())
        assertEquals(Fault.Busy, manager.start("call_1"))
        assertEquals(Fault.Busy, manager.answer(request()))
        assertTrue(captures.isEmpty() && answers.isEmpty())
    }

    @Test
    fun `a cancelled handover lets sessions begin again`() {
        manager.beginHandoff()
        manager.cancelHandoff()
        assertEquals(Fault.None, manager.start("call_1"))
    }

    @Test
    fun `a message session mutes the call first and unmutes when it ends`() {
        assertEquals(Fault.None, manager.answer(request()))
        assertEquals(listOf(true), mutes)
        manager.stop()
        assertEquals(listOf(true, false), mutes)
    }

    @Test
    fun `listen in unmutes and silences the call again while a message runs`() {
        manager.answer(request())
        assertEquals(Fault.None, manager.listen(true))
        assertEquals(Fault.None, manager.listen(false))
        assertEquals(listOf(true, false, true), mutes)
    }

    @Test
    fun `listen in with no message session is refused and changes nothing`() {
        assertEquals(Fault.NotRecording, manager.listen(true))
        manager.start("call_1")
        assertEquals(Fault.NotRecording, manager.listen(true))
        assertTrue(mutes.isEmpty())
    }

    @Test
    fun `a message that cannot start leaves the call unmuted`() {
        route = Fault.NoPlayRoute
        manager.answer(request())
        assertTrue(mutes.isEmpty())
    }

    @Test
    fun `a new recording after an unstopped message gives the call its sound back`() {
        manager.answer(request())
        answers.single().isActive = false
        manager.start("call_1")
        assertEquals(listOf(true, false), mutes)
    }

    @Test
    fun `a message that ends by itself gives the call its sound back and refuses listen`() {
        manager.answer(request())
        val session = answers.single()
        session.phase = AnswerPhase.Done
        manager.messageEnded(session)
        assertEquals(listOf(true, false), mutes)
        assertEquals(Fault.NotRecording, manager.listen(false))
        assertEquals(listOf(true, false), mutes)
    }

    @Test
    fun `a normal recording never touches the call's mute`() {
        manager.start("call_1")
        manager.stop()
        assertTrue(mutes.isEmpty())
    }

    @Test
    fun `a listen that lands while stop is finishing can't mute the call again afterwards`() {
        manager.answer(request())
        manager.listen(true)
        val session = answers.single()
        session.inStop = java.util.concurrent.CountDownLatch(1)
        val stopper = Thread { manager.stop() }.apply { start() }
        session.stopEntered.await()
        // Stop is inside the session's own (slow) stop; the session still counts as running.
        assertEquals(Fault.None, manager.listen(false))
        session.inStop!!.countDown()
        stopper.join()
        assertEquals(listOf(true, false, true, false), mutes)
    }

    @Test
    fun `an old stop's trailing unmute doesn't undo a newer message's mute`() {
        manager.answer(request("vm_1"))
        val old = answers.single()
        old.inStop = java.util.concurrent.CountDownLatch(1)
        val stopper = Thread { manager.stop() }.apply { start() }
        old.stopEntered.await()
        old.isActive = false
        // The old message counts as over, so a new one can begin while its stop is still finishing.
        assertEquals(Fault.None, manager.answer(request("vm_2")))
        old.inStop!!.countDown()
        stopper.join()
        assertEquals(true, mutes.last())
        assertEquals(2, answers.size)
    }

    @Test
    fun `a lost start reply can be retried without reopening the audio`() {
        assertEquals(Fault.None, manager.start("call_1"))
        assertEquals(Fault.None, manager.start("call_1"))
        assertEquals(1, captures.size)
        assertEquals(Fault.Busy, manager.start("call_2"))
    }

    @Test
    fun `handoff and new captures wait until the file has finished`() {
        manager.start("call_1")
        val recording = captures.single()
        val release = CountDownLatch(1)
        recording.release = release
        val stopper = Thread { manager.stop() }.apply { start() }
        try {
            assertTrue(recording.finishing.await(2, TimeUnit.SECONDS))
            assertTrue(manager.isBusy)
            assertEquals(Fault.Busy, manager.beginHandoff())
            assertEquals(Fault.Busy, manager.start("call_1"))
            assertEquals(Fault.Busy, manager.start("call_2"))
            assertEquals(Fault.Busy, manager.answer(request()))
        } finally {
            release.countDown()
            stopper.join()
        }
        assertEquals(Fault.None, manager.beginHandoff())
        assertEquals(Fault.Busy, manager.beginHandoff())
    }

    @Test
    fun `a refreshed heartbeat cancels a stale timeout`() {
        manager.start("call_1")
        assertFalse(manager.stop { false }.ok)
        assertEquals("call_1", manager.status().recordingId)
        assertEquals(0, captures.single().stops)
    }
}
