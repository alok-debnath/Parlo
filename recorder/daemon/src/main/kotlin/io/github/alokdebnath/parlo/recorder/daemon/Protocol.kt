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
    const val VERSION = 4
    const val PORT = 28_543

    /** IPv4 loopback, named explicitly: `getLoopbackAddress()` may pick `::1`. */
    const val HOST = "127.0.0.1"

    const val PING: Byte = 'P'.code.toByte()
    const val AUTH: Byte = 'A'.code.toByte()

    /** Start recording. Args: recording id. Reply: a [Fault] code, [Fault.None] on success. */
    const val START: Byte = 'R'.code.toByte()

    /** Stop and finish the file. Reply: ok, id, bytes, duration ms, peak level, [Fault] code. */
    const val STOP: Byte = 'S'.code.toByte()

    /** Current state; also the app's heartbeat. Reply: id or "", elapsed ms, peak level. */
    const val STATUS: Byte = 'T'.code.toByte()

    /** Stream a finished file. Args: id. Reply: length (-1 if missing), then the bytes. */
    const val FETCH: Byte = 'F'.code.toByte()

    /** Delete a finished file. Args: id. Reply: ok. */
    const val DELETE: Byte = 'D'.code.toByte()

    /** Finished files not yet fetched. Reply: count, then each id. */
    const val LIST: Byte = 'L'.code.toByte()

    /**
     * Take a message: play a greeting into the call, a beep, then record the caller (downlink
     * only) until a limit or silence ends it. Args: recording id, max length ms, silence ms,
     * uplink route ([ROUTE_AUTO] and friends), greeting length, greeting bytes (a PCM WAV file;
     * length 0 means beep only). Reply: a [Fault] code, [Fault.None] on success. The call must already be answered.
     * Finish it with [STOP], which also ends it early.
     */
    const val ANSWER: Byte = 'V'.code.toByte()

    /**
     * Turn the caller's voice on or off for the answered call. Args: boolean, true to hear the
     * caller. [ANSWER] silences the call's playback (the voice-call stream, muted, so nothing
     * comes out of the earpiece, speaker or headset) and ending the session restores it; this
     * flips it in between, for "Listen in". Reply: a [Fault] code, [Fault.NotRecording] when no
     * message session is running. STABLE: older daemons close the connection on it.
     */
    const val LISTEN: Byte = 'I'.code.toByte()

    /** Progress of the latest [ANSWER], kept until the next one. Reply: an [AnswerStatus]. */
    const val ANSWER_STATUS: Byte = 'U'.code.toByte()

    /** Switch wireless debugging off; the daemon keeps running while USB debugging is on. */
    const val WIRELESS_DEBUGGING_OFF: Byte = 'W'.code.toByte()

    /**
     * Grant (or take back) the `WRITE_SECURE_SETTINGS` permission of the app this daemon runs
     * from; only the shell user can, and with it the app can switch wireless debugging on itself
     * to bring the recorder back after a restart. Args: boolean, true to grant, false to revoke.
     * The package comes from the daemon's own class path, never from the caller. Reply: boolean,
     * true when the change was made.
     */
    const val SECURE_SETTINGS: Byte = 'E'.code.toByte()

    /**
     * Grant (or take back) the app's `ACCESS_LOCAL_NETWORK` (Android 17 and later), with which it
     * finds wireless debugging's port through mDNS without the system's device picker. Taking it
     * back ends the app's process. Args and reply as for [SECURE_SETTINGS].
     */
    const val LOCAL_NETWORK: Byte = 'K'.code.toByte()

    /**
     * Read the carrier's no-answer forwarding (CFNRy) of the default voice subscription.
     * Reply: a [ForwardingReply].
     */
    const val FORWARDING_GET: Byte = 'G'.code.toByte()

    /**
     * Change it. Args: seconds, [MIN_NO_REPLY_SECONDS]..[MAX_NO_REPLY_SECONDS] to set the timer
     * keeping the number, or 0 to switch no-answer forwarding off. Reply: a [ForwardingWrite].
     */
    const val FORWARDING_SET: Byte = 'N'.code.toByte()

    /**
     * Replace this daemon with a newer build's, so an app update needs no help from the user. Args:
     * a [HandoffRequest]. Reply: a [Fault] code; on [Fault.None] the new daemon has been started
     * and this one exits at once, which frees the port the new one waits for.
     *
     * STABLE: this command, its byte and its [HandoffRequest] layout must never change. Daemons
     * of every past build receive it from the newest app, so a change would strand them. A daemon
     * from before this command existed closes the connection without a reply.
     */
    const val HANDOFF: Byte = 'H'.code.toByte()

    /** Stop recording and exit. Reply: ok. */
    const val QUIT: Byte = 'Q'.code.toByte()

    /** Greeting routes: how the greeting is put into the call's uplink. */
    const val ROUTE_AUTO: Byte = 0

    /** A media track aimed at the telephony output: "in-call music". */
    const val ROUTE_IN_CALL_MUSIC: Byte = 1

    /** The call-screening system API's uplink injection track. */
    const val ROUTE_CALL_SCREENING: Byte = 2

    /** Carriers take the no-answer timer in steps of 5 seconds, from 5 to 30 (3GPP). */
    const val MIN_NO_REPLY_SECONDS = 5
    const val MAX_NO_REPLY_SECONDS = 30
    const val NO_REPLY_STEP_SECONDS = 5

    /** Largest greeting the daemon accepts, in bytes. */
    const val MAX_GREETING_BYTES = 8 * 1024 * 1024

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

/**
 * Why a request failed. The daemon runs as the shell user with no app resources, so it sends a
 * code and the app words it; a code this build does not know reads as [Failed].
 */
enum class Fault(val code: Byte) {
    None(0),

    /** Anything not listed below; the daemon's log has the detail. */
    Failed(1),
    NotRecording(2),
    Busy(3),
    BadRequest(4),
    AudioUnavailable(5),
    RecordingStopped(6),
    GreetingFailed(7),
    NoPlayRoute(8),
    ;

    companion object {
        fun fromCode(code: Byte): Fault = entries.firstOrNull { it.code == code } ?: Failed
    }
}

/** The result of [Protocol.STOP]. */
data class StopResult(
    val ok: Boolean,
    val id: String,
    val bytes: Long,
    val durationMillis: Long,
    /** Loudest sample seen, 0–32767; 0 means the capture was silent. */
    val peakLevel: Int,
    val fault: Fault,
) {
    fun writeTo(out: DataOutputStream) {
        out.writeBoolean(ok)
        out.writeUTF(id)
        out.writeLong(bytes)
        out.writeLong(durationMillis)
        out.writeInt(peakLevel)
        out.writeByte(fault.code.toInt())
    }

    companion object {
        fun readFrom(input: DataInputStream) = StopResult(
            ok = input.readBoolean(),
            id = input.readUTF(),
            bytes = input.readLong(),
            durationMillis = input.readLong(),
            peakLevel = input.readInt(),
            fault = Fault.fromCode(input.readByte()),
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

/** Where an [Protocol.ANSWER] session is. */
enum class AnswerPhase(val code: Byte) {
    Idle(0),
    Greeting(1),
    Recording(2),

    /** A limit or silence ended the message; the file is finished by [Protocol.STOP]. */
    Done(3),

    /** The session was stopped and its file finished. */
    Stopped(4),
    ;

    companion object {
        fun fromCode(code: Byte): AnswerPhase = entries.firstOrNull { it.code == code } ?: Idle
    }
}

/** Why recording a message ended by itself. */
enum class EndReason(val code: Byte) {
    None(0),
    MaxLength(1),

    /** The caller spoke, then went quiet. */
    Silence(2),

    /** The caller never said anything. */
    NoSpeech(3),

    /** The call audio stopped arriving: the caller hung up. */
    CallEnded(4),
    ;

    companion object {
        fun fromCode(code: Byte): EndReason = entries.firstOrNull { it.code == code } ?: None
    }
}

/** The result of [Protocol.ANSWER_STATUS]. */
data class AnswerStatus(
    val id: String,
    val phase: AnswerPhase,
    /** Time spent recording the caller, not counting the greeting. */
    val recordedMillis: Long,
    /** How much of the recording was louder than background noise. */
    val speechMillis: Long,
    val peakLevel: Int,
    val endReason: EndReason,
    /** Set when the greeting could not be played or the capture could not open. */
    val fault: Fault,
) {
    fun writeTo(out: DataOutputStream) {
        out.writeUTF(id)
        out.writeByte(phase.code.toInt())
        out.writeLong(recordedMillis)
        out.writeLong(speechMillis)
        out.writeInt(peakLevel)
        out.writeByte(endReason.code.toInt())
        out.writeByte(fault.code.toInt())
    }

    companion object {
        val IDLE = AnswerStatus("", AnswerPhase.Idle, 0, 0, 0, EndReason.None, Fault.None)

        fun readFrom(input: DataInputStream) = AnswerStatus(
            id = input.readUTF(),
            phase = AnswerPhase.fromCode(input.readByte()),
            recordedMillis = input.readLong(),
            speechMillis = input.readLong(),
            peakLevel = input.readInt(),
            endReason = EndReason.fromCode(input.readByte()),
            fault = Fault.fromCode(input.readByte()),
        )
    }
}

/** What the app asks of [Protocol.ANSWER]. */
class AnswerRequest(
    val id: String,
    val maxMillis: Int,
    val silenceMillis: Int,
    val route: Byte,
    /** A PCM WAV file, or empty for the beep alone. */
    val greeting: ByteArray,
) {
    fun writeTo(out: DataOutputStream) {
        out.writeUTF(id)
        out.writeInt(maxMillis)
        out.writeInt(silenceMillis)
        out.writeByte(route.toInt())
        out.writeInt(greeting.size)
        out.write(greeting)
    }

    companion object {
        /** Reads a request; throws if the greeting size is out of bounds. */
        fun readFrom(input: DataInputStream): AnswerRequest {
            val id = input.readUTF()
            val max = input.readInt()
            val silence = input.readInt()
            val route = input.readByte()
            val size = input.readInt()
            require(size in 0..Protocol.MAX_GREETING_BYTES) { "Greeting too large" }
            return AnswerRequest(id, max, silence, route, ByteArray(size).also(input::readFully))
        }
    }
}

/** Whether the phone's no-answer forwarding could be read, and what it is. */
enum class ForwardingStatus(val code: Byte) {
    /** Android 12 or older, or the phone refused to say. */
    Unsupported(0),

    /** Unanswered calls are not forwarded. */
    NotActive(1),

    /** Unanswered calls go to a number after a timer. */
    Active(2),
    ;

    companion object {
        fun fromCode(code: Byte): ForwardingStatus = entries.firstOrNull { it.code == code } ?: Unsupported
    }
}

/** The result of [Protocol.FORWARDING_GET]. */
data class ForwardingReply(
    val status: ForwardingStatus,
    /** The number unanswered calls go to; empty unless [ForwardingStatus.Active]. */
    val number: String,
    /** Seconds the call rings before it is forwarded; 0 unless [ForwardingStatus.Active]. */
    val timerSeconds: Int,
    /** Why it is unsupported, for the log. */
    val message: String,
) {
    fun writeTo(out: DataOutputStream) {
        out.writeByte(status.code.toInt())
        out.writeUTF(number)
        out.writeInt(timerSeconds)
        out.writeUTF(message)
    }

    companion object {
        fun readFrom(input: DataInputStream) = ForwardingReply(
            status = ForwardingStatus.fromCode(input.readByte()),
            number = input.readUTF(),
            timerSeconds = input.readInt(),
            message = input.readUTF(),
        )
    }
}

/** The result of [Protocol.FORWARDING_SET]. */
data class ForwardingWrite(val ok: Boolean, val message: String) {
    fun writeTo(out: DataOutputStream) {
        out.writeBoolean(ok)
        out.writeUTF(message)
    }

    companion object {
        fun readFrom(input: DataInputStream) = ForwardingWrite(input.readBoolean(), input.readUTF())
    }
}

/**
 * What a daemon needs to start its successor: the new build's APK, the new token and the new
 * build id. The daemon never runs anything the app sends. It runs one fixed command line, only
 * after [isAcceptableFrom] has checked that the APK is this app's own, installed by the system.
 * See [Protocol.HANDOFF]: this layout is stable and must never change.
 */
class HandoffRequest(val apkPath: String, val token: String, val build: String) {
    fun writeTo(out: DataOutputStream) {
        out.writeUTF(apkPath)
        out.writeUTF(token)
        out.writeUTF(build)
    }

    /**
     * True when the fields are well formed and [apkPath] is the base APK of the package that the
     * running daemon's class path ([ownClassPath], `:`-separated) belongs to. A fresh install or
     * update puts the package in a new folder, so the folder's random part may differ but the
     * package may not.
     */
    fun isAcceptableFrom(ownClassPath: String): Boolean {
        val ownPackage = ownClassPath.split(':').firstNotNullOfOrNull(::packageOf) ?: return false
        return packageOf(apkPath) == ownPackage &&
            token.length == TOKEN_LENGTH && TOKEN_PATTERN.matches(token) &&
            BUILD_PATTERN.matches(build)
    }

    companion object {
        const val TOKEN_LENGTH = 64
        private val TOKEN_PATTERN = Regex("[0-9a-f]+")
        private val BUILD_PATTERN = Regex("[A-Za-z0-9._-]{1,64}")

        // /data/app/[~~random/]<package>-<random>/base.apk
        private val APK_PATTERN =
            Regex(
                "/data/app/(?:~~[A-Za-z0-9+=_-]+/)?([A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)*)-[A-Za-z0-9+=_-]+/base\\.apk",
            )

        /** The package an installed base APK path belongs to, or null if it isn't one. */
        fun packageOf(apkPath: String): String? = APK_PATTERN.matchEntire(apkPath)?.groupValues?.get(1)

        fun readFrom(input: DataInputStream) = HandoffRequest(input.readUTF(), input.readUTF(), input.readUTF())
    }
}
