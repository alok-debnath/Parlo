package io.github.alokdebnath.parlo.recorder.daemon

import android.os.SystemClock
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.BindException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Serves [Protocol] requests on the loopback interface, one request per connection.
 *
 * Recording itself is driven entirely by the app: it sends [Protocol.START] when a call it
 * wants recorded connects and [Protocol.STOP] when the call ends. While recording, the app's
 * [Protocol.STATUS] requests (or [Protocol.ANSWER_STATUS] while taking a message) double as a
 * heartbeat; if they stop (the app died mid-call), the recording is closed after
 * [HEARTBEAT_TIMEOUT_MILLIS] so it never runs forever. Which session may run when is
 * [SessionManager]'s business.
 */
internal class ControlServer(private val token: ByteArray, private val build: String, private val directory: File) {
    private val sessions: SessionManager = SessionManager(
        openCapture = { id -> CallCapture(id, directory).also { it.start() } },
        openAnswer = { request -> CallAnswerer(request, directory, onDone = { messageEnded(it) }).also { it.start() } },
        routeProblem = GreetingPlayer::routeProblem,
        setCallMuted = CallMute::set,
    )

    private fun messageEnded(session: AnswerSession) = sessions.messageEnded(session)

    @Volatile private var lastHeartbeat = SystemClock.elapsedRealtime()

    fun serve(onQuit: () -> Unit) {
        Thread(::watchHeartbeat, "heartbeat").apply { isDaemon = true }.start()
        bind().use { server ->
            DaemonLog.info("Listening on ${server.localSocketAddress}")
            // Only the daemon that holds the port may know no session of an earlier one is running.
            CallMute.releaseLeftover()
            Thread({ CaptureFiles.recover(directory) }, "recover").start()
            while (true) {
                val socket = server.accept()
                Thread({ handle(socket, onQuit) }, "client").apply { isDaemon = true }.start()
            }
        }
    }

    /**
     * Opens the port, waiting for a predecessor that is handing over to let go of it. The
     * predecessor starts this daemon first and exits right after, so the port frees within moments.
     */
    private fun bind(): ServerSocket {
        val deadline = SystemClock.elapsedRealtime() + BIND_WAIT_MILLIS
        while (true) {
            try {
                return ServerSocket(Protocol.PORT, BACKLOG, InetAddress.getByName(Protocol.HOST))
            } catch (e: BindException) {
                if (SystemClock.elapsedRealtime() > deadline) throw e
                Thread.sleep(BIND_RETRY_MILLIS)
            }
        }
    }

    private fun handle(socket: Socket, onQuit: () -> Unit) = socket.use {
        socket.soTimeout = READ_TIMEOUT_MILLIS
        val input = DataInputStream(socket.getInputStream().buffered())
        val output = DataOutputStream(socket.getOutputStream().buffered())
        try {
            when (input.readByte()) {
                Protocol.PING -> {
                    output.writeInt(Protocol.VERSION)
                    output.writeUTF(build)
                }

                Protocol.AUTH -> if (authenticate(input, output)) command(input.readByte(), input, output, onQuit)

                else -> return
            }
            output.flush()
        } catch (_: SocketTimeoutException) {
            DaemonLog.warn("Client timed out")
        } catch (e: Exception) {
            DaemonLog.warn("Client error: $e")
        }
    }

    private fun authenticate(input: DataInputStream, output: DataOutputStream): Boolean {
        val clientNonce = ByteArray(Protocol.NONCE_SIZE).also(input::readFully)
        val daemonNonce = Protocol.newNonce()
        output.write(daemonNonce)
        output.write(Protocol.daemonProof(token, clientNonce, daemonNonce))
        output.flush()
        val proof = ByteArray(Protocol.MAC_SIZE).also(input::readFully)
        val ok = Protocol.proofsMatch(Protocol.clientProof(token, clientNonce, daemonNonce), proof)
        if (!ok) DaemonLog.warn("Rejected a client with a wrong token")
        return ok
    }

    private fun command(command: Byte, input: DataInputStream, output: DataOutputStream, onQuit: () -> Unit) {
        // Carrier-forwarding commands are not signs the app is alive, so they leave the heartbeat alone.
        if (command != Protocol.FORWARDING_GET && command != Protocol.FORWARDING_SET) {
            lastHeartbeat = SystemClock.elapsedRealtime()
        }
        when (command) {
            Protocol.START -> {
                val id = input.readUTF()
                output.writeByte(sessions.start(id).code.toInt())
            }

            Protocol.STOP -> sessions.stop().writeTo(output)

            Protocol.ANSWER -> {
                val fault = runCatching { sessions.answer(AnswerRequest.readFrom(input)) }
                    .getOrElse { it.toFault() }
                output.writeByte(fault.code.toInt())
            }

            Protocol.LISTEN -> output.writeByte(sessions.listen(input.readBoolean()).code.toInt())

            Protocol.ANSWER_STATUS -> sessions.answerStatus().writeTo(output)

            Protocol.STATUS -> sessions.status().writeTo(output)

            Protocol.FETCH -> fetch(input.readUTF(), output)

            Protocol.DELETE -> {
                val id = input.readUTF()
                output.writeBoolean(Protocol.isValidId(id) && finishedFile(id).delete())
            }

            Protocol.LIST -> {
                CaptureFiles.recover(directory)
                val recording = sessions.status().recordingId
                val message = sessions.answerStatus().takeUnless { it.phase == AnswerPhase.Stopped }?.id
                val ids = directory.listFiles().orEmpty()
                    .filter { it.extension == Protocol.FILE_EXTENSION }
                    .map { it.nameWithoutExtension }
                    .filter { Protocol.isValidId(it) && it != recording && it != message }
                output.writeInt(ids.size)
                ids.forEach(output::writeUTF)
            }

            Protocol.FORWARDING_GET -> CarrierForwarding.read(ShellEnvironment.context).writeTo(output)

            Protocol.FORWARDING_SET ->
                CarrierForwarding.write(ShellEnvironment.context, input.readInt()).writeTo(output)

            Protocol.WIRELESS_DEBUGGING_OFF -> output.writeBoolean(wirelessDebuggingOff())

            Protocol.SECURE_SETTINGS -> output.writeBoolean(setSecureSettings(input.readBoolean()))

            Protocol.LOCAL_NETWORK -> output.writeBoolean(setLocalNetwork(input.readBoolean()))

            Protocol.HANDOFF -> {
                val fault = handOff(input)
                output.writeByte(fault.code.toInt())
                if (fault == Fault.None) {
                    output.flush()
                    onQuit()
                }
            }

            Protocol.QUIT -> {
                sessions.stop()
                output.writeBoolean(true)
                output.flush()
                onQuit()
            }
        }
    }

    /**
     * Starts the newer build's daemon and reports whether it is on its way; the caller then
     * exits, which frees the port. Refused while a recording or message is in progress, which
     * exiting would cut off. The new daemon is started before this one lets go, so a failure
     * leaves this one serving.
     */
    private fun handOff(input: DataInputStream): Fault {
        val request = runCatching { HandoffRequest.readFrom(input) }.getOrNull() ?: return Fault.BadRequest
        val ownApk = System.getProperty("java.class.path").orEmpty()
        if (!request.isAcceptableFrom(ownApk)) {
            DaemonLog.warn("Refused a handoff to an unexpected APK")
            return Fault.BadRequest
        }
        // A start that races in after the claim is refused, so the exit cuts nothing off.
        val claim = sessions.beginHandoff()
        if (claim != Fault.None) return claim
        DaemonLog.info("Handing over to build ${request.build}")
        return runCatching { Handoff.start(request, directory) }.fold(
            onSuccess = { Fault.None },
            onFailure = {
                DaemonLog.warn("Handoff failed: $it")
                sessions.cancelHandoff()
                Fault.Failed
            },
        )
    }

    private fun fetch(id: String, output: DataOutputStream) {
        val file = finishedFile(id)
        if (!Protocol.isValidId(id) || !file.isFile) {
            output.writeLong(-1)
            return
        }
        output.writeLong(file.length())
        file.inputStream().use { it.copyTo(output, FETCH_CHUNK) }
    }

    private fun finishedFile(id: String) = File(directory, "$id.${Protocol.FILE_EXTENSION}")

    /**
     * Switches wireless debugging off, but only while USB debugging is on: adbd then keeps
     * running, and with it this process. Without USB debugging it would kill the recorder.
     */
    private fun wirelessDebuggingOff(): Boolean = runCatching {
        if (shell("settings", "get", "global", "adb_enabled").trim() != "1") return false
        shell("settings", "put", "global", "adb_wifi_enabled", "0")
        true
    }.getOrDefault(false)

    /**
     * Grants or revokes this daemon's own app's `WRITE_SECURE_SETTINGS` with the fixed `pm` command,
     * which hides the permission API's differences between Android versions. Idempotent.
     */
    private fun setSecureSettings(grant: Boolean): Boolean = setPermission(SECURE_SETTINGS, grant)

    /**
     * Grants or revokes the app's `ACCESS_LOCAL_NETWORK` (Android 17 and later), with which it finds
     * wireless debugging's port through mDNS without the system's device picker. Revoking a
     * runtime permission ends the app's process, so the app asks for that only while it is out of
     * sight. On older Android the permission doesn't exist and this fails.
     */
    private fun setLocalNetwork(grant: Boolean): Boolean = setPermission(LOCAL_NETWORK, grant)

    private fun setPermission(permission: String, grant: Boolean): Boolean = runCatching {
        val app = HandoffRequest.packageOf(System.getProperty("java.class.path").orEmpty().substringBefore(':'))
            ?: return false
        pm(if (grant) "grant" else "revoke", app, permission)
    }.getOrDefault(false)

    private fun pm(vararg args: String): Boolean {
        val process = ProcessBuilder("pm", *args).redirectErrorStream(true).start()
        process.inputStream.readBytes()
        return process.waitFor() == 0
    }

    private fun shell(vararg command: String): String {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        return process.inputStream.bufferedReader().readText().also { process.waitFor() }
    }

    private fun watchHeartbeat() {
        while (true) {
            Thread.sleep(HEARTBEAT_CHECK_MILLIS)
            val silentFor = SystemClock.elapsedRealtime() - lastHeartbeat
            if (silentFor > HEARTBEAT_TIMEOUT_MILLIS && sessions.isBusy) {
                sessions.stop { SystemClock.elapsedRealtime() - lastHeartbeat > HEARTBEAT_TIMEOUT_MILLIS }
            }
        }
    }

    private companion object {
        const val SECURE_SETTINGS = "android.permission.WRITE_SECURE_SETTINGS"
        const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
        const val BACKLOG = 8
        const val BIND_WAIT_MILLIS = 15_000L
        const val BIND_RETRY_MILLIS = 100L
        const val READ_TIMEOUT_MILLIS = 15_000
        const val FETCH_CHUNK = 64 * 1024
        const val HEARTBEAT_CHECK_MILLIS = 15_000L
        const val HEARTBEAT_TIMEOUT_MILLIS = 120_000L
    }
}
