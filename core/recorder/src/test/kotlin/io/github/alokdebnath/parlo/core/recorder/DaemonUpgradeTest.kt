package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.recorder.daemon.Protocol
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DaemonUpgradeTest {
    private val build = "401-100"
    private val stale = DaemonProbe(Protocol.VERSION, "400-50")

    private class Calls {
        var handOffs = 0
        var awaits = 0
    }

    private suspend fun run(
        probe: DaemonProbe?,
        result: HandoffResult,
        awaited: Boolean = true,
        calls: Calls = Calls(),
    ) = upgradeStaleDaemon(
        probe = { probe },
        buildId = build,
        handOff = {
            calls.handOffs++
            result
        },
        awaitNew = {
            calls.awaits++
            awaited
        },
    )

    @Test
    fun `an older build or version is stale, the current one is not`() {
        assertTrue(stale.isStale(build))
        assertTrue(DaemonProbe(Protocol.VERSION - 1, "").isStale(build))
        assertFalse(DaemonProbe(Protocol.VERSION, build).isStale(build))
    }

    @Test
    fun `a stale daemon is asked to hand over first and the new one awaited`() = runTest {
        val calls = Calls()
        assertEquals(UpgradeOutcome.Upgraded, run(stale, HandoffResult.Started, calls = calls))
        assertEquals(1, calls.handOffs)
        assertEquals(1, calls.awaits)
    }

    @Test
    fun `a daemon that does not understand the handoff leaves the route's own start`() = runTest {
        val calls = Calls()
        assertEquals(UpgradeOutcome.Unavailable, run(stale, HandoffResult.Unsupported, calls = calls))
        assertEquals(0, calls.awaits)
    }

    @Test
    fun `a failed handoff or a new daemon that never answers falls back`() = runTest {
        assertEquals(UpgradeOutcome.Unavailable, run(stale, HandoffResult.Failed))
        assertEquals(UpgradeOutcome.Unavailable, run(stale, HandoffResult.Started, awaited = false))
    }

    @Test
    fun `a handoff whose reply was lost still waits for the successor`() = runTest {
        val calls = Calls()
        assertEquals(UpgradeOutcome.Upgraded, run(stale, HandoffResult.Lost, calls = calls))
        assertEquals(1, calls.awaits)
        assertEquals(UpgradeOutcome.Unavailable, run(stale, HandoffResult.Lost, awaited = false))
    }

    @Test
    fun `a daemon busy recording is left alone`() = runTest {
        assertEquals(UpgradeOutcome.Busy, run(stale, HandoffResult.Busy))
    }

    @Test
    fun `a current or missing daemon is not asked anything`() = runTest {
        val calls = Calls()
        assertEquals(
            UpgradeOutcome.NotStale,
            run(DaemonProbe(Protocol.VERSION, build), HandoffResult.Started, calls = calls),
        )
        assertEquals(UpgradeOutcome.NotStale, run(null, HandoffResult.Started, calls = calls))
        assertEquals(0, calls.handOffs)
    }
}
