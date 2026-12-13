package io.github.alokdebnath.parlo.core.recorder

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.adb.AdbConnection
import io.github.alokdebnath.parlo.core.adb.AdbDiscovery
import io.github.alokdebnath.parlo.core.adb.AdbKey
import io.github.alokdebnath.parlo.core.adb.AdbPairing
import io.github.alokdebnath.parlo.recorder.daemon.AnswerRequest
import io.github.alokdebnath.parlo.recorder.daemon.AnswerStatus
import io.github.alokdebnath.parlo.recorder.daemon.DaemonStatus
import io.github.alokdebnath.parlo.recorder.daemon.ForwardingStatus
import io.github.alokdebnath.parlo.recorder.daemon.Protocol
import io.github.alokdebnath.parlo.recorder.daemon.RecorderDaemon
import io.github.alokdebnath.parlo.recorder.daemon.StopResult
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Whether calls can be recorded right now. */
enum class RecorderAvailability {
    /** Parlo has never been paired with wireless debugging. */
    NotPaired,

    /** Paired, but the recorder process isn't running (after a reboot, or not started yet). */
    Stopped,

    Starting,

    Running,
}

data class RecorderState(
    val availability: RecorderAvailability = RecorderAvailability.NotPaired,
    /** The last problem, for Settings to show. */
    val problem: RecorderProblem? = null,
)

/** Why setting up or starting the recorder failed, each with its own explanation in the UI. */
enum class RecorderProblem {
    PairingDialogNotFound,
    WrongCode,
    WirelessDebuggingOff,
    NotAuthorised,
    DaemonDidNotStart,
    UsbDebuggingOff,
}

/**
 * Sets up and runs the recorder daemon: pairs with wireless debugging, starts the daemon as the
 * shell user from Parlo's own APK, and gives the rest of the app [DaemonClient] access to it.
 *
 * Everything here is suspend and safe to call from the main thread.
 */
@Singleton
class RecorderManager @Inject constructor(@ApplicationContext private val context: Context) {
    private val directory = File(context.noBackupFilesDir, "recorder")
    private val tokenFile = File(directory, "token")
    private val discovery by lazy { AdbDiscovery(context) }
    private val client = DaemonClient(::token)
    private val launchLock = Mutex()

    private val _state = MutableStateFlow(RecorderState(availabilityAtRest()))
    val state: StateFlow<RecorderState> = _state.asStateFlow()

    private val key by lazy { AdbKey.loadOrCreate(directory) }

    /** Checks whether the daemon is up and current, and updates [state]. */
    suspend fun refresh(): Boolean = io {
        val running = client.ping() == buildId()
        _state.update {
            if (it.availability == RecorderAvailability.Starting) {
                it
            } else {
                it.copy(availability = if (running) RecorderAvailability.Running else availabilityAtRest())
            }
        }
        running
    }

    /**
     * Pairs using the code shown in Developer options → Wireless debugging → Pair device with
     * pairing code. That dialog must be open, because only then does adbd listen for pairing.
     */
    suspend fun pair(code: String): Boolean = io {
        val port = discovery.findPairingPort()
        if (port == null) {
            fail(RecorderProblem.PairingDialogNotFound)
            return@io false
        }
        val paired = runCatching { AdbPairing.pair(LOOPBACK, port, code.trim(), key, deviceName()) }
        if (paired.isFailure) {
            Log.w(TAG, "Pairing failed", paired.exceptionOrNull())
            fail(RecorderProblem.WrongCode)
            return@io false
        }
        File(directory, PAIRED_MARKER).writeText(System.currentTimeMillis().toString())
        _state.value = RecorderState(RecorderAvailability.Stopped)
        true
    }

    /**
     * Starts the daemon over wireless debugging if it isn't already running. With
     * [keepRunning], it then switches wireless debugging off, which only happens while USB
     * debugging keeps adbd (and so the daemon) alive.
     */
    suspend fun ensureRunning(keepRunning: Boolean): Boolean = launchLock.withLock {
        if (refresh()) return@withLock true
        if (!isPaired()) {
            fail(RecorderProblem.NotAuthorised, RecorderAvailability.NotPaired)
            return@withLock false
        }
        _state.value = RecorderState(RecorderAvailability.Starting)
        io { launch(keepRunning) }
    }

    /** Stops the daemon, for "Turn off call recording". */
    suspend fun shutDown() = io {
        client.quit()
        _state.value = RecorderState(availabilityAtRest())
    }

    /** Forgets the pairing. adbd still lists the old key until removed in Wireless debugging. */
    suspend fun unpair() = io {
        client.quit()
        directory.deleteRecursively()
        _state.value = RecorderState(RecorderAvailability.NotPaired)
    }

    internal suspend fun startRecording(id: String): String? = io {
        runCatching { client.start(id) }.getOrElse { it.message ?: "The recorder is not running" }
    }

    internal suspend fun stopRecording(): StopResult? = io { runCatching { client.stop() }.getOrNull() }

    internal suspend fun status(): DaemonStatus? = io { runCatching { client.status() }.getOrNull() }

    internal suspend fun startAnswering(request: AnswerRequest): String? = io {
        runCatching { client.answer(request) }.getOrElse { it.message ?: "The recorder is not running" }
    }

    internal suspend fun answerStatus(): AnswerStatus? = io { runCatching { client.answerStatus() }.getOrNull() }

    internal suspend fun discard(id: String): Boolean = io { runCatching { client.delete(id) }.getOrDefault(false) }

    internal suspend fun fetch(id: String, target: File): Boolean = io {
        runCatching { client.fetch(id, target) && client.delete(id) }.getOrDefault(false)
    }

    /** Recordings the daemon finished but the app never collected (the app died mid-call). */
    internal suspend fun leftovers(): List<String> = io { runCatching { client.list() }.getOrDefault(emptyList()) }

    /**
     * The carrier's no-answer forwarding, read through the daemon (only the shell user may).
     * [ForwardingState.Unavailable] when the daemon is not running.
     */
    suspend fun carrierNoReplyForwarding(): ForwardingState = io {
        runCatching { client.forwarding() }.fold(
            onSuccess = { reply ->
                when (reply.status) {
                    ForwardingStatus.Unsupported -> ForwardingState.Unsupported
                    ForwardingStatus.NotActive -> ForwardingState.NotActive
                    ForwardingStatus.Active -> ForwardingState.Active(reply.number, reply.timerSeconds)
                }
            },
            onFailure = { ForwardingState.Unavailable },
        )
    }

    /** Sets how long the carrier lets a call ring before forwarding it; [seconds] is 5 to 30 in steps of 5. */
    suspend fun setNoReplyTimer(seconds: Int): Boolean = io {
        seconds in CarrierVoicemail.TIMER_SECONDS &&
            runCatching { client.setForwarding(seconds).ok }.getOrDefault(false)
    }

    /** Switches off the carrier's forwarding of unanswered calls. */
    suspend fun disableNoReplyForwarding(): Boolean = io {
        runCatching { client.setForwarding(0).ok }.getOrDefault(false)
    }

    fun isPaired(): Boolean = File(directory, PAIRED_MARKER).isFile && AdbKey.exists(directory)

    private suspend fun launch(keepRunning: Boolean): Boolean {
        val port = discovery.findConnectPort()
        if (port == null) {
            fail(RecorderProblem.WirelessDebuggingOff, RecorderAvailability.Stopped)
            return false
        }
        val token = Protocol.newToken()
        val launched = runCatching {
            AdbConnection.open(LOOPBACK, port, key).use { adb ->
                tokenFile.writeText(token)
                adb.exec(launchCommand(token))
            }
        }
        if (launched.isFailure) {
            Log.w(TAG, "Could not launch the recorder", launched.exceptionOrNull())
            fail(RecorderProblem.NotAuthorised, RecorderAvailability.Stopped)
            return false
        }
        repeat(START_POLLS) {
            delay(START_POLL_MILLIS)
            if (client.ping() == buildId()) {
                _state.value = RecorderState(RecorderAvailability.Running)
                if (keepRunning && !client.wirelessDebuggingOff()) {
                    _state.update { it.copy(problem = RecorderProblem.UsbDebuggingOff) }
                }
                return true
            }
        }
        Log.w(TAG, "The recorder did not answer after launch: ${launched.getOrNull()}")
        fail(RecorderProblem.DaemonDidNotStart, RecorderAvailability.Stopped)
        return false
    }

    /**
     * Replaces any older daemon and starts this build's, detached from the ADB session so it
     * keeps running after the connection closes. The token goes in the environment, which only
     * the shell user can read, rather than in argv, which `ps` shows.
     */
    private fun launchCommand(token: String): String {
        val dir = Protocol.WORK_DIR
        val main = RecorderDaemon::class.java.name
        return "mkdir -p $dir && chmod 700 $dir; " +
            // -x matches the process name exactly; -f would also match this very shell, whose
            // command line contains the name.
            "pkill -x ${Protocol.PROCESS_NAME}; " +
            "${Protocol.ENV_TOKEN}=$token ${Protocol.ENV_BUILD}=${buildId()} " +
            "CLASSPATH=${context.applicationInfo.sourceDir} " +
            "setsid nohup app_process / --nice-name=${Protocol.PROCESS_NAME} $main " +
            "</dev/null >$dir/daemon.log 2>&1 & " +
            // adbd ends the job when this command's stream closes, so stay until the daemon has
            // detached into its own session and logged its first line.
            "for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do [ -s $dir/daemon.log ] && break; sleep 0.2; done"
    }

    /** Changes whenever Parlo is updated, so an update replaces the running daemon. */
    private fun buildId(): String {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        return "${info.longVersionCode}-${info.lastUpdateTime}"
    }

    private fun token(): ByteArray? = runCatching { Protocol.tokenBytes(tokenFile.readText().trim()) }.getOrNull()

    private fun availabilityAtRest() = if (isPaired()) RecorderAvailability.Stopped else RecorderAvailability.NotPaired

    private fun fail(problem: RecorderProblem, availability: RecorderAvailability = _state.value.availability) {
        _state.value = RecorderState(availability, problem)
    }

    private fun deviceName() = "Parlo (${Build.MODEL})"

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    private companion object {
        const val TAG = "RecorderManager"
        const val LOOPBACK = "127.0.0.1"
        const val PAIRED_MARKER = "paired"
        const val START_POLLS = 20
        const val START_POLL_MILLIS = 250L
    }
}
