package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.recorder.daemon.AnswerRequest
import io.github.alokdebnath.parlo.recorder.daemon.AnswerStatus
import io.github.alokdebnath.parlo.recorder.daemon.DaemonStatus
import io.github.alokdebnath.parlo.recorder.daemon.Fault
import io.github.alokdebnath.parlo.recorder.daemon.ForwardingReply
import io.github.alokdebnath.parlo.recorder.daemon.ForwardingWrite
import io.github.alokdebnath.parlo.recorder.daemon.Protocol
import io.github.alokdebnath.parlo.recorder.daemon.StopResult
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/** Talks [Protocol] to the recorder daemon. Every call is blocking; use a background thread. */
internal class DaemonClient(private val token: () -> ByteArray?) {
    /** The daemon's build id, or null when nothing answers. */
    fun ping(): String? = runCatching {
        connect().use { socket ->
            val (input, output) = socket.streams()
            output.writeByte(Protocol.PING.toInt())
            output.flush()
            if (input.readInt() != Protocol.VERSION) return null
            input.readUTF()
        }
    }.getOrNull()

    /** True when any daemon answers, even one of another version, which [ping] does not count. */
    fun isAnswering(): Boolean = runCatching {
        connect().use { socket ->
            val (input, output) = socket.streams()
            output.writeByte(Protocol.PING.toInt())
            output.flush()
            input.readInt()
        }
    }.isSuccess

    fun start(id: String): Fault = request(Protocol.START, { writeUTF(id) }) { Fault.fromCode(readByte()) }

    fun stop(): StopResult = request(Protocol.STOP) { StopResult.readFrom(this) }

    fun status(): DaemonStatus = request(Protocol.STATUS) { DaemonStatus.readFrom(this) }

    /** Starts taking a message from the answered call; [Fault.None] on success, else the reason. */
    fun answer(request: AnswerRequest): Fault =
        request(Protocol.ANSWER, { request.writeTo(this) }) { Fault.fromCode(readByte()) }

    fun answerStatus(): AnswerStatus = request(Protocol.ANSWER_STATUS) { AnswerStatus.readFrom(this) }

    /** Copies a finished recording to [target]; false if the daemon has no such file. */
    fun fetch(id: String, target: File): Boolean = request(Protocol.FETCH, { writeUTF(id) }) {
        val length = readLong()
        if (length < 0) return@request false
        val partial = File(target.path + ".part")
        try {
            partial.outputStream().use { out ->
                val buffer = ByteArray(BUFFER)
                var left = length
                while (left > 0) {
                    val n = read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                    if (n < 0) throw IOException("Recording transfer cut short")
                    out.write(buffer, 0, n)
                    left -= n
                }
            }
            partial.renameTo(target)
        } finally {
            // Gone after a rename; what a failed transfer left is not wanted.
            partial.delete()
        }
    }

    fun delete(id: String): Boolean = request(Protocol.DELETE, { writeUTF(id) }) { readBoolean() }

    fun list(): List<String> = request(Protocol.LIST) { List(readInt()) { readUTF() } }

    fun forwarding(): ForwardingReply = request(Protocol.FORWARDING_GET) { ForwardingReply.readFrom(this) }

    /** Sets the no-answer timer, or switches no-answer forwarding off when [seconds] is 0. */
    fun setForwarding(seconds: Int): ForwardingWrite =
        request(Protocol.FORWARDING_SET, { writeInt(seconds) }) { ForwardingWrite.readFrom(this) }

    fun wirelessDebuggingOff(): Boolean = request(Protocol.WIRELESS_DEBUGGING_OFF) { readBoolean() }

    fun quit() {
        runCatching { request(Protocol.QUIT) { readBoolean() } }
    }

    private fun <T> request(command: Byte, args: DataOutputStream.() -> Unit = {}, reply: DataInputStream.() -> T): T {
        val secret = token() ?: throw IOException("The recorder isn't set up")
        connect().use { socket ->
            val (input, output) = socket.streams()
            val clientNonce = Protocol.newNonce()
            output.writeByte(Protocol.AUTH.toInt())
            output.write(clientNonce)
            output.flush()
            val daemonNonce = ByteArray(Protocol.NONCE_SIZE).also(input::readFully)
            val proof = ByteArray(Protocol.MAC_SIZE).also(input::readFully)
            // Something else on the port that can't prove the token gets nothing from Parlo.
            if (!Protocol.proofsMatch(Protocol.daemonProof(secret, clientNonce, daemonNonce), proof)) {
                throw IOException("The recorder didn't prove itself")
            }
            output.write(Protocol.clientProof(secret, clientNonce, daemonNonce))
            output.writeByte(command.toInt())
            output.args()
            output.flush()
            return input.reply()
        }
    }

    private fun connect() = Socket().apply {
        connect(InetSocketAddress(Protocol.HOST, Protocol.PORT), CONNECT_TIMEOUT_MILLIS)
        soTimeout = READ_TIMEOUT_MILLIS
    }

    private fun Socket.streams() =
        DataInputStream(getInputStream().buffered()) to DataOutputStream(getOutputStream().buffered())

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 1_000
        const val READ_TIMEOUT_MILLIS = 20_000
        const val BUFFER = 64 * 1024
    }
}
