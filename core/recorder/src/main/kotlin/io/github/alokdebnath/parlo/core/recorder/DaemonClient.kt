package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.recorder.daemon.AnswerRequest
import io.github.alokdebnath.parlo.recorder.daemon.AnswerStatus
import io.github.alokdebnath.parlo.recorder.daemon.DaemonStatus
import io.github.alokdebnath.parlo.recorder.daemon.Fault
import io.github.alokdebnath.parlo.recorder.daemon.ForwardingReply
import io.github.alokdebnath.parlo.recorder.daemon.ForwardingWrite
import io.github.alokdebnath.parlo.recorder.daemon.HandoffRequest
import io.github.alokdebnath.parlo.recorder.daemon.Protocol
import io.github.alokdebnath.parlo.recorder.daemon.StopResult
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/** Talks [Protocol] to the recorder daemon. Every call is blocking; use a background thread. */
internal class DaemonClient(private val tokens: TokenStore, private val connect: () -> Socket = ::connectToDaemon) {
    /** The version and build id of whatever daemon answers, or null when nothing does. */
    fun probe(): DaemonProbe? = runCatching {
        connect().use { socket ->
            val (input, output) = socket.streams()
            output.writeByte(Protocol.PING.toInt())
            output.flush()
            val version = input.readInt()
            // An older daemon may send nothing more than its version.
            DaemonProbe(version, if (version == Protocol.VERSION) input.readUTF() else "")
        }
    }.getOrNull()

    /** The daemon's build id, or null when nothing answers or it speaks another version. */
    fun ping(): String? = probe()?.takeIf { it.version == Protocol.VERSION }?.build

    /** True when any daemon answers, even one of another version, which [ping] does not count. */
    fun isAnswering(): Boolean = probe() != null

    /**
     * Asks the running daemon, which holds the saved token, to start the build in [request] and
     * exit. See [Protocol.HANDOFF].
     */
    fun handoff(request: HandoffRequest): HandoffResult = try {
        when (request(Protocol.HANDOFF, { request.writeTo(this) }) { Fault.fromCode(readByte()) }) {
            Fault.None -> HandoffResult.Started
            Fault.Busy -> HandoffResult.Busy
            else -> HandoffResult.Failed
        }
    } catch (_: EOFException) {
        // A daemon from before handoffs closes the connection on a command it doesn't know.
        HandoffResult.Unsupported
    } catch (_: IOException) {
        HandoffResult.Lost
    }

    fun start(id: String): Fault = request(Protocol.START, { writeUTF(id) }) { Fault.fromCode(readByte()) }

    fun stop(): StopResult = request(Protocol.STOP) { StopResult.readFrom(this) }

    fun status(timeout: Int = READ_TIMEOUT_MILLIS): DaemonStatus = request(Protocol.STATUS, timeout = timeout) {
        DaemonStatus.readFrom(this)
    }

    /** Starts taking a message from the answered call; [Fault.None] on success, else the reason. */
    fun answer(request: AnswerRequest): Fault =
        request(Protocol.ANSWER, { request.writeTo(this) }) { Fault.fromCode(readByte()) }

    /**
     * Plays the caller ([on]) or silences them again. [Fault.NotRecording] when no message session
     * runs; null from a daemon that predates the command (it closes the connection).
     */
    fun listen(on: Boolean): Fault? = try {
        request(Protocol.LISTEN, { writeBoolean(on) }) { Fault.fromCode(readByte()) }
    } catch (_: EOFException) {
        null
    }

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

    /** Has the daemon grant (or, with [grant] false, revoke) the app's `WRITE_SECURE_SETTINGS`; true when it did. */
    fun setSecureSettings(grant: Boolean): Boolean =
        request(Protocol.SECURE_SETTINGS, { writeBoolean(grant) }) { readBoolean() }

    /** Has the daemon grant (or revoke) the app's `ACCESS_LOCAL_NETWORK`; revoking ends this process. */
    fun setLocalNetwork(grant: Boolean): Boolean =
        request(Protocol.LOCAL_NETWORK, { writeBoolean(grant) }) { readBoolean() }

    fun quit() {
        runCatching { request(Protocol.QUIT) { readBoolean() } }
    }

    private fun <T> request(
        command: Byte,
        args: DataOutputStream.() -> Unit = {
        },
        timeout: Int = READ_TIMEOUT_MILLIS,
        reply: DataInputStream.() -> T,
    ): T {
        val secrets = tokens.candidates()
        if (secrets.isEmpty()) throw IOException("The recorder isn't set up")
        // The daemon proves itself before the app proves anything, so a wrong guess costs a
        // connection and reveals nothing. The second secret is a pending one from a handover.
        for ((index, secret) in secrets.withIndex()) {
            val result = connect().use { socket ->
                if (timeout != READ_TIMEOUT_MILLIS) socket.soTimeout = timeout
                val (input, output) = socket.streams()
                val clientNonce = Protocol.newNonce()
                output.writeByte(Protocol.AUTH.toInt())
                output.write(clientNonce)
                output.flush()
                val daemonNonce = ByteArray(Protocol.NONCE_SIZE).also(input::readFully)
                val proof = ByteArray(Protocol.MAC_SIZE).also(input::readFully)
                if (!Protocol.proofsMatch(Protocol.daemonProof(secret, clientNonce, daemonNonce), proof)) {
                    return@use null
                }
                output.write(Protocol.clientProof(secret, clientNonce, daemonNonce))
                output.writeByte(command.toInt())
                output.args()
                output.flush()
                Reply(input.reply())
            } ?: continue
            if (index > 0) tokens.promotePending()
            return result.value
        }
        // Something else on the port that can't prove the token gets nothing from Parlo.
        throw IOException("The recorder didn't prove itself")
    }

    private class Reply<T>(val value: T)

    private fun Socket.streams() =
        DataInputStream(getInputStream().buffered()) to DataOutputStream(getOutputStream().buffered())

    private companion object {
        const val BUFFER = 64 * 1024
    }
}

private const val CONNECT_TIMEOUT_MILLIS = 1_000
private const val READ_TIMEOUT_MILLIS = 20_000

private fun connectToDaemon() = Socket().apply {
    connect(InetSocketAddress(Protocol.HOST, Protocol.PORT), CONNECT_TIMEOUT_MILLIS)
    soTimeout = READ_TIMEOUT_MILLIS
}
