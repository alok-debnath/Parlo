package io.github.alokdebnath.parlo.recorder.daemon

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {
    @Test
    fun `ids that could escape the work directory are refused`() {
        assertTrue(Protocol.isValidId("2026-12-12_call-1"))
        listOf("", "../x", "a/b", "a b", "x".repeat(65), "call.m4a").forEach { assertFalse(it, Protocol.isValidId(it)) }
    }

    @Test
    fun `token survives the hex round trip`() {
        val hex = Protocol.newToken()
        assertEquals(64, hex.length)
        assertEquals(hex, Protocol.tokenBytes(hex).joinToString("") { "%02x".format(it) })
    }

    @Test
    fun `daemon and client proofs differ and depend on the token`() {
        val token = Protocol.tokenBytes(Protocol.newToken())
        val other = Protocol.tokenBytes(Protocol.newToken())
        val nc = Protocol.newNonce()
        val nd = Protocol.newNonce()
        val daemon = Protocol.daemonProof(token, nc, nd)
        assertFalse(Protocol.proofsMatch(daemon, Protocol.clientProof(token, nc, nd)))
        assertFalse(Protocol.proofsMatch(daemon, Protocol.daemonProof(other, nc, nd)))
        assertTrue(Protocol.proofsMatch(daemon, Protocol.daemonProof(token, nc, nd)))
    }

    @Test
    fun `stop result round trips`() {
        val result = StopResult(false, "call1", 52_129, 4_074, 32_734, Fault.RecordingStopped)
        val bytes = ByteArrayOutputStream().also { result.writeTo(DataOutputStream(it)) }.toByteArray()
        assertEquals(result, StopResult.readFrom(DataInputStream(ByteArrayInputStream(bytes))))
    }

    @Test
    fun `an error is turned into the fault the app is told`() {
        assertEquals(Fault.AudioUnavailable, CallAudioUnavailable(null).toFault())
        assertEquals(Fault.Failed, IllegalStateException("anything").toFault())
    }

    @Test
    fun `a fault code this build does not know reads as a generic failure`() {
        assertEquals(Fault.AudioUnavailable, Fault.fromCode(Fault.AudioUnavailable.code))
        assertEquals(Fault.Failed, Fault.fromCode(99))
    }

    @Test
    fun `status round trips with no recording`() {
        val status = DaemonStatus(null, 0, 0)
        val bytes = ByteArrayOutputStream().also { status.writeTo(DataOutputStream(it)) }.toByteArray()
        assertEquals(status, DaemonStatus.readFrom(DataInputStream(ByteArrayInputStream(bytes))))
        assertArrayEquals(byteArrayOf(0, 0), bytes.copyOfRange(0, 2))
    }

    @Test
    fun `listen command byte is stable and distinct`() {
        assertEquals('I'.code.toByte(), Protocol.LISTEN)
        val bytes = ByteArrayOutputStream().also { DataOutputStream(it).writeBoolean(true) }.toByteArray()
        assertTrue(DataInputStream(ByteArrayInputStream(bytes)).readBoolean())
    }
}
