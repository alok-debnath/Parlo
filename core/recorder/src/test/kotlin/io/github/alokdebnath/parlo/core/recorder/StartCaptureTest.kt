package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.core.model.ArchiveFileName
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.recorder.daemon.DaemonStatus
import io.github.alokdebnath.parlo.recorder.daemon.Fault
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StartCaptureTest {
    @Test
    fun `hangup during launch prevents starting audio`() = runTest {
        var live = true
        val result = startCapture({ live }, {
            live = false
            true
        }, { error("Started after hangup") }, { false })
        assertNull(result)
    }

    @Test
    fun `a lost reply with our id needs no second start`() = runTest {
        var starts = 0
        val result = startCapture({ true }, { true }, {
            starts++
            null
        }, { true })
        assertEquals(Fault.None, result)
        assertEquals(1, starts)
    }

    @Test
    fun `busy retries are bounded`() = runTest {
        var starts = 0
        val result = startCapture({ true }, { true }, {
            starts++
            Fault.Busy
        }, { false })
        assertEquals(Fault.Busy, result)
        assertEquals(19, starts)
    }

    @Test
    fun `no retry after the call ends during handover`() = runTest {
        var starts = 0
        val result = startCapture({ starts == 0 }, { true }, {
            starts++
            Fault.Busy
        }, { false })
        assertNull(result)
        assertEquals(1, starts)
    }

    @Test
    fun `a twelve second handoff still starts the capture`() = runTest {
        var starts = 0
        val result = startCapture({ true }, { true }, { if (++starts <= 12) Fault.Busy else Fault.None }, { false })
        assertEquals(Fault.None, result)
        assertEquals(13, starts)
    }

    @Test
    fun `a temporary outage does not abandon a live recording`() = runTest {
        var probes = 0
        val status = confirmedStatus { if (++probes < 5) null else DaemonStatus("call_1", 0, 1) }
        assertEquals("call_1", status?.recordingId)
        assertEquals(5, probes)
    }

    @Test
    fun `sustained outage stops probing and a definite answer returns immediately`() = runTest {
        var probes = 0
        assertNull(
            confirmedStatus {
                probes++
                null
            },
        )
        assertEquals(5, probes)
        assertEquals(
            "other",
            confirmedStatus {
                probes++
                DaemonStatus("other", 0, 1)
            }?.recordingId,
        )
        assertEquals(6, probes)
    }

    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `both parts retain their exact call identity across process recreation`() {
        val name = ArchiveFileName(Instant.fromEpochMilliseconds(123456789), "+1 555", CallDirection.Outgoing)
        val pending = PendingCalls(folder.root)
        pending.remember("call_1", name)
        pending.remember("call_2", name)
        val recovered = PendingCalls(folder.root)
        recovered.forget("call_1")
        assertNull(recovered.read("call_1"))
        assertEquals(name, recovered.read("call_2"))
    }

    @Test
    fun `restart only an eligible call without a competing session and at most twice`() {
        assertEquals(true, canResumePart(null, 0, true))
        assertEquals(true, canResumePart(DaemonStatus(null, 0, 0), 1, true))
        assertEquals(false, canResumePart(DaemonStatus("other", 0, 0), 0, true))
        assertEquals(false, canResumePart(null, 2, true))
        assertEquals(false, canResumePart(null, 0, false))
    }
}
