package io.github.alokdebnath.parlo.recorder.daemon

import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * The wire protocol between Parlo and its recorder daemon, shared by both sides.
 *
 * The daemon listens on [HOST]:[PORT]. Each connection carries one request:
 *
 * - [PING] needs no secret. The daemon answers its [VERSION] and the build id it was started
 *   with, so the app can tell a stale daemon from the current one.
 * - Every other request starts with [AUTH] and a mutual challenge. The daemon proves first that
 *   it knows the token, so a process squatting on the port never learns anything; then the app
 *   proves it and sends one command. The token itself never crosses the socket.
 *
 * Numbers are big-endian; strings are `DataOutputStream.writeUTF` strings.
 */
object Protocol {
    const val VERSION = 1
    const val PORT = 28_543

    /** IPv4 loopback, named explicitly: `getLoopbackAddress()` may pick `::1`. */
    const val HOST = "127.0.0.1"

    const val PING: Byte = 'P'.code.toByte()
    const val AUTH: Byte = 'A'.code.toByte()

    /** Start recording. Args: recording id. Reply: ok, message. */
    const val START: Byte = 'R'.code.toByte()

    /** Stop and finish the file. Reply: ok, id, bytes, duration ms, peak level, message. */
    const val STOP: Byte = 'S'.code.toByte()

    /** Current state; also the app's heartbeat. Reply: id or "", elapsed ms, peak level. */
    const val STATUS: Byte = 'T'.code.toByte()

    /** Stream a finished file. Args: id. Reply: length (-1 if missing), then the bytes. */
    const val FETCH: Byte = 'F'.code.toByte()

    /** Delete a finished file. Args: id. Reply: ok. */
    const val DELETE: Byte = 'D'.code.toByte()

    /** Finished files not yet fetched. Reply: count, then each id. */
    const val LIST: Byte = 'L'.code.toByte()

    /** Switch wireless debugging off; the daemon keeps running while USB debugging is on. */
    const val WIRELESS_DEBUGGING_OFF: Byte = 'W'.code.toByte()

    /** Stop recording and exit. Reply: ok. */
    const val QUIT: Byte = 'Q'.code.toByte()

    const val NONCE_SIZE = 16
    const val MAC_SIZE = 32

    /** Environment variables the launcher passes; environment, not argv, keeps the token out of `ps`. */
    const val ENV_TOKEN = "PARLO_RECORDER_TOKEN"
    const val ENV_BUILD = "PARLO_RECORDER_BUILD"

    /** Process name, for `pkill -f`. */
    const val PROCESS_NAME = "parlo-recorder"

    /** Where the daemon keeps recordings until the app fetches them. */
    const val WORK_DIR = "/data/local/tmp/parlo"

    /** File type of finished recordings. */
    const val FILE_EXTENSION = "m4a"

    private val idPattern = Regex("[A-Za-z0-9_-]{1,64}")

    /** Recording ids become file names, so only plain names are allowed. */
    fun isValidId(id: String): Boolean = idPattern.matches(id)

    fun newNonce(): ByteArray = ByteArray(NONCE_SIZE).also(SecureRandom()::nextBytes)

    /** Proof that the daemon knows [token], bound to both nonces. */
    fun daemonProof(token: ByteArray, clientNonce: ByteArray, daemonNonce: ByteArray): ByteArray =
        mac(token, "parlo-recorder-daemon", clientNonce, daemonNonce)

    /** Proof that the app knows [token], bound to both nonces. */
    fun clientProof(token: ByteArray, clientNonce: ByteArray, daemonNonce: ByteArray): ByteArray =
        mac(token, "parlo-recorder-client", clientNonce, daemonNonce)

    /** Constant-time comparison, so timing leaks nothing about a proof. */
    fun proofsMatch(expected: ByteArray, actual: ByteArray): Boolean = MessageDigest.isEqual(expected, actual)

    private fun mac(token: ByteArray, label: String, clientNonce: ByteArray, daemonNonce: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(token, "HmacSHA256"))
            update(label.toByteArray())
            update(clientNonce)
            update(daemonNonce)
            doFinal()
        }

    /** Hex token text, as passed in [ENV_TOKEN], to bytes. */
    fun tokenBytes(hex: String): ByteArray {
        require(hex.length % 2 == 0 && hex.isNotEmpty()) { "Bad token" }
        return ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    fun newToken(): String = ByteArray(32).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
}

/** The result of [Protocol.STOP]. */
data class StopResult(
    val ok: Boolean,
    val id: String,
    val bytes: Long,
    val durationMillis: Long,
    /** Loudest sample seen, 0–32767; 0 means the capture was silent. */
    val peakLevel: Int,
    val message: String,
) {
    fun writeTo(out: DataOutputStream) {
        out.writeBoolean(ok)
        out.writeUTF(id)
        out.writeLong(bytes)
        out.writeLong(durationMillis)
        out.writeInt(peakLevel)
        out.writeUTF(message)
    }

    companion object {
        fun readFrom(input: DataInputStream) = StopResult(
            ok = input.readBoolean(),
            id = input.readUTF(),
            bytes = input.readLong(),
            durationMillis = input.readLong(),
            peakLevel = input.readInt(),
            message = input.readUTF(),
        )
    }
}

/** The result of [Protocol.STATUS]. */
data class DaemonStatus(val recordingId: String?, val elapsedMillis: Long, val peakLevel: Int) {
    fun writeTo(out: DataOutputStream) {
        out.writeUTF(recordingId.orEmpty())
        out.writeLong(elapsedMillis)
        out.writeInt(peakLevel)
    }

    companion object {
        fun readFrom(input: DataInputStream) = DaemonStatus(
            recordingId = input.readUTF().ifEmpty { null },
            elapsedMillis = input.readLong(),
            peakLevel = input.readInt(),
        )
    }
}
