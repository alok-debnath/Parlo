package io.github.alokdebnath.parlo.recorder.daemon

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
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
    private val sessions = SessionManager(
        openCapture = { id -> CallCapture(id, directory).also { it.start() } },
        openAnswer = { request -> CallAnswerer(request, directory).also { it.start() } },
        routeProblem = GreetingPlayer::routeProblem,
    )

    @Volatile private var lastHeartbeat = System.currentTimeMillis()

    fun serve(onQuit: () -> Unit) {
        Thread(::watchHeartbeat, "heartbeat").apply { isDaemon = true }.start()
        ServerSocket(Protocol.PORT, BACKLOG, InetAddress.getByName(Protocol.HOST)).use { server ->
            DaemonLog.info("Listening on ${server.localSocketAddress}")
            while (true) {
                val socket = server.accept()
                Thread({ handle(socket, onQuit) }, "client").apply { isDaemon = true }.start()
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
            lastHeartbeat = System.currentTimeMillis()
        }
        when (command) {
            Protocol.START -> {
                val id = input.readUTF()
                val error = sessions.start(id)
                output.writeBoolean(error == null)
                output.writeUTF(error.orEmpty())
            }

            Protocol.STOP -> sessions.stop().writeTo(output)

            Protocol.ANSWER -> {
                val error = runCatching { sessions.answer(AnswerRequest.readFrom(input)) }.getOrElse {
                    it.message
                        ?: it.toString()
                }
                output.writeBoolean(error == null)
                output.writeUTF(error.orEmpty())
            }

            Protocol.ANSWER_STATUS -> sessions.answerStatus().writeTo(output)

            Protocol.STATUS -> sessions.status().writeTo(output)

            Protocol.FETCH -> fetch(input.readUTF(), output)

            Protocol.DELETE -> {
                val id = input.readUTF()
                output.writeBoolean(Protocol.isValidId(id) && finishedFile(id).delete())
            }

            Protocol.LIST -> {
                val ids = directory.listFiles().orEmpty()
                    .filter { it.extension == Protocol.FILE_EXTENSION }
                    .map { it.nameWithoutExtension }
                    .filter(Protocol::isValidId)
                output.writeInt(ids.size)
                ids.forEach(output::writeUTF)
            }

            Protocol.FORWARDING_GET -> CarrierForwarding.read(ShellEnvironment.context).writeTo(output)

            Protocol.FORWARDING_SET ->
                CarrierForwarding.write(ShellEnvironment.context, input.readInt()).writeTo(output)

            Protocol.WIRELESS_DEBUGGING_OFF -> output.writeBoolean(wirelessDebuggingOff())

            Protocol.QUIT -> {
                sessions.stop()
                output.writeBoolean(true)
                output.flush()
                onQuit()
            }
        }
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

    private fun shell(vararg command: String): String {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        return process.inputStream.bufferedReader().readText().also { process.waitFor() }
    }

    private fun watchHeartbeat() {
        while (true) {
            Thread.sleep(HEARTBEAT_CHECK_MILLIS)
            val silentFor = System.currentTimeMillis() - lastHeartbeat
            if (silentFor > HEARTBEAT_TIMEOUT_MILLIS && sessions.isBusy) {
                DaemonLog.warn("No word from the app for ${silentFor}ms; closing the recording")
                sessions.stop()
            }
        }
    }

    private companion object {
        const val BACKLOG = 8
        const val READ_TIMEOUT_MILLIS = 15_000
        const val FETCH_CHUNK = 64 * 1024
        const val HEARTBEAT_CHECK_MILLIS = 15_000L
        const val HEARTBEAT_TIMEOUT_MILLIS = 120_000L
    }
}
