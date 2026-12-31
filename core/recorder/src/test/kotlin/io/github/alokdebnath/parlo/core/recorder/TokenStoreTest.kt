package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.recorder.daemon.DaemonStatus
import io.github.alokdebnath.parlo.recorder.daemon.Protocol
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.net.Socket
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TokenStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private fun store() = TokenStore(folder.newFolder())

    @Test
    fun `the current token is kept until a new one is made`() {
        val store = store()
        assertNull(store.current())
        val first = store.currentOrNew()
        assertEquals(first, store.currentOrNew())
        assertEquals(1, store.candidates().size)
    }

    @Test
    fun `first launch needs no promotion and a refused replacement preserves access`() {
        val store = store()
        val first = checkNotNull(store.prepareReplacement())
        assertEquals(first, store.current())
        val replacement = checkNotNull(store.prepareReplacement())
        assertEquals(listOf(first, replacement), store.candidates().map(::hex))
        store.dropPending()
        assertEquals(listOf(first), store.candidates().map(::hex))
    }

    @Test
    fun `a pending token is tried after the current one and dropped on request`() {
        val store = store()
        val current = store.currentOrNew()
        val pending = Protocol.newToken()
        assertTrue(store.savePending(pending))
        assertEquals(listOf(current, pending), store.candidates().map(::hex))
        store.dropPending()
        assertEquals(listOf(current), store.candidates().map(::hex))
    }

    @Test
    fun `promoting makes the pending token current`() {
        val store = store()
        store.currentOrNew()
        val pending = Protocol.newToken()
        store.savePending(pending)
        val before = store.generation
        store.promotePending()
        assertEquals(pending, store.current())
        assertEquals(listOf(pending), store.candidates().map(::hex))
        assertTrue(store.generation > before)
    }

    @Test
    fun `a new current token drops a stale pending one`() {
        val store = store()
        store.savePending(Protocol.newToken())
        val fresh = store.newCurrent()
        assertEquals(listOf(fresh), store.candidates().map(::hex))
    }

    @Test
    fun `a damaged token file counts as none`() {
        val dir = folder.newFolder()
        File(dir, "token").writeText("not hex")
        assertNull(TokenStore(dir).current())
    }

    @Test
    fun `the client falls back to the pending token and promotes it`() {
        val store = store()
        store.currentOrNew()
        val newToken = Protocol.newToken()
        store.savePending(newToken)
        // A daemon that already runs with the new token, as after an interrupted handover.
        val client = DaemonClient(store, connect = { PipeSocket.connectTo(Protocol.tokenBytes(newToken)) })
        assertEquals(null, client.status().recordingId)
        assertEquals(newToken, store.current())
    }

    @Test
    fun `a daemon that holds neither token gets nothing`() {
        val store = store()
        store.currentOrNew()
        store.savePending(Protocol.newToken())
        val client = DaemonClient(store, connect = { PipeSocket.connectTo(Protocol.tokenBytes(Protocol.newToken())) })
        assertTrue(runCatching { client.status() }.isFailure)
    }

    /** An in-memory connection to a fake daemon that knows [token], so no network is needed. */
    private class PipeSocket private constructor(
        private val toDaemon: PipedOutputStream,
        private val fromDaemon: PipedInputStream,
    ) : Socket() {
        override fun getOutputStream(): OutputStream = toDaemon

        override fun getInputStream(): InputStream = fromDaemon

        override fun close() {
            toDaemon.close()
            fromDaemon.close()
        }

        companion object {
            fun connectTo(token: ByteArray): PipeSocket {
                val request = PipedInputStream(PIPE_SIZE)
                val reply = PipedInputStream(PIPE_SIZE)
                val socket = PipeSocket(PipedOutputStream(request), reply)
                // Connected here, before the client reads, rather than on the daemon's thread.
                val replies = PipedOutputStream(reply)
                thread(isDaemon = true) {
                    serve(DataInputStream(request), DataOutputStream(replies), token)
                }
                return socket
            }

            private fun serve(input: DataInputStream, output: DataOutputStream, token: ByteArray) {
                runCatching {
                    input.readByte()
                    val clientNonce = ByteArray(Protocol.NONCE_SIZE).also(input::readFully)
                    val daemonNonce = Protocol.newNonce()
                    output.write(daemonNonce)
                    output.write(Protocol.daemonProof(token, clientNonce, daemonNonce))
                    output.flush()
                    // Only a client holding the token sends its proof and command; the others hang up.
                    input.readFully(ByteArray(Protocol.MAC_SIZE))
                    input.readByte()
                    DaemonStatus(null, 0, 0).writeTo(output)
                    output.flush()
                }
            }

            private const val PIPE_SIZE = 4096
        }
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
}
