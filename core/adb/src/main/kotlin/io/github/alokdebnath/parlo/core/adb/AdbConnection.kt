package io.github.alokdebnath.parlo.core.adb

import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A connection to adbd over wireless debugging (TLS), able to run shell commands.
 *
 * The ADB transport protocol (AOSP `docs/dev/protocol.md`): 24-byte little-endian headers
 * followed by a payload. After `CNXN`, adbd answers `STLS`; both sides switch to TLS, adbd
 * checks Parlo's key against the paired one, and sends its own `CNXN`.
 *
 * Commands run one at a time ([exec] is synchronized): each opens one `exec:` stream, reads it
 * to the end and closes it, so no stream is ever left half-open in adbd.
 */
class AdbConnection private constructor(private val socket: Socket) : Closeable {
    private lateinit var input: InputStream
    private lateinit var output: OutputStream
    private var maxPayload = MAX_PAYLOAD
    private var nextLocalId = 1

    /** Runs [command] with `sh -c` semantics, without a terminal, and returns its output. */
    @Synchronized
    fun exec(command: String): String {
        val localId = nextLocalId++
        send(A_OPEN, localId, 0, "exec:$command\u0000".toByteArray())
        var remoteId = 0
        val out = StringBuilder()
        while (true) {
            val message = read()
            if (message.arg1 != localId) continue // A leftover of an earlier stream.
            when (message.command) {
                A_OKAY -> remoteId = message.arg0

                A_WRTE -> {
                    out.append(String(message.payload))
                    send(A_OKAY, localId, message.arg0)
                }

                A_CLSE -> {
                    if (remoteId != 0) send(A_CLSE, localId, remoteId)
                    return out.toString()
                }
            }
        }
    }

    override fun close() = socket.close()

    private fun handshake(key: AdbKey, host: String, port: Int) {
        input = socket.getInputStream().buffered()
        output = socket.getOutputStream()
        send(A_CNXN, VERSION, MAX_PAYLOAD, "host::\u0000".toByteArray())
        var message = read()
        if (message.command == A_STLS) {
            send(A_STLS, STLS_VERSION, 0)
            val tls = Tls.handshake(Tls.context(key), socket, host, port)
            input = tls.inputStream.buffered()
            output = tls.outputStream
            message = read()
        }
        when (message.command) {
            A_CNXN -> maxPayload = minOf(MAX_PAYLOAD, message.arg1)
            A_AUTH -> throw IOException("adbd wants USB-style authorisation; use wireless debugging")
            else -> throw IOException("Unexpected ${message.name} while connecting")
        }
    }

    private fun send(command: Int, arg0: Int, arg1: Int, payload: ByteArray = EMPTY) {
        require(payload.size <= maxPayload) { "Payload too large" }
        val header = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(command)
            .putInt(arg0)
            .putInt(arg1)
            .putInt(payload.size)
            .putInt(payload.sumOf { it.toInt() and 0xFF })
            .putInt(command.inv())
        output.write(header.array())
        output.write(payload)
        output.flush()
    }

    private fun read(): Message {
        val header = ByteBuffer.wrap(readFully(HEADER_SIZE)).order(ByteOrder.LITTLE_ENDIAN)
        val command = header.int
        val arg0 = header.int
        val arg1 = header.int
        val length = header.int
        header.int // Checksum: not checked since protocol version 0x01000001.
        if (header.int != command.inv()) throw IOException("Corrupt ADB header")
        if (length !in 0..MAX_PAYLOAD) throw IOException("ADB payload too large: $length")
        return Message(command, arg0, arg1, readFully(length))
    }

    private fun readFully(size: Int): ByteArray {
        val bytes = ByteArray(size)
        var read = 0
        while (read < size) {
            val n = input.read(bytes, read, size - read)
            if (n < 0) throw EOFException("adbd closed the connection")
            read += n
        }
        return bytes
    }

    private class Message(val command: Int, val arg0: Int, val arg1: Int, val payload: ByteArray) {
        val name: String get() = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(command).array()
            .toString(Charsets.US_ASCII)
    }

    companion object {
        private const val A_CNXN = 0x4e584e43
        private const val A_AUTH = 0x48545541
        private const val A_OPEN = 0x4e45504f
        private const val A_OKAY = 0x59414b4f
        private const val A_CLSE = 0x45534c43
        private const val A_WRTE = 0x45545257
        private const val A_STLS = 0x534c5453
        private const val VERSION = 0x01000001
        private const val STLS_VERSION = 0x01000000
        private const val MAX_PAYLOAD = 256 * 1024
        private const val HEADER_SIZE = 24
        private const val CONNECT_TIMEOUT_MILLIS = 5_000
        private const val READ_TIMEOUT_MILLIS = 15_000
        private val EMPTY = ByteArray(0)

        /** Connects and authenticates with [key]; blocking. Throws if Parlo isn't paired. */
        fun open(host: String, port: Int, key: AdbKey): AdbConnection {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MILLIS)
                socket.soTimeout = READ_TIMEOUT_MILLIS
                socket.tcpNoDelay = true
                return AdbConnection(socket).apply { handshake(key, host, port) }
            } catch (e: Exception) {
                socket.close()
                throw e
            }
        }
    }
}
