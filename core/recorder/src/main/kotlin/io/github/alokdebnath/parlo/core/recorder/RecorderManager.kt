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
import io.github.alokdebnath.parlo.recorder.daemon.StopResult
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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

/** Paired and wanted, but down: stopping it on purpose is not a pause. */
internal fun isPaused(availability: RecorderAvailability, stoppedByUser: Boolean) =
    availability == RecorderAvailability.Stopped && !stoppedByUser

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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tokenLock = Any()

    // Set from binder threads; guarded by tokenLock.
    private var watchJob: Job? = null

    private val _state = MutableStateFlow(RecorderState(availabilityAtRest()))
    val state: StateFlow<RecorderState> = _state.asStateFlow()

    private val key by lazy { AdbKey.loadOrCreate(directory) }

    /** Checks whether the daemon is up and current, and updates [state]. */
    suspend fun refresh(): Boolean = io {
        val running = client.ping() == buildId()
        if (running) clearStoppedByUser()
        // Also finds a daemon the app did not start (from a computer), so the screen shows it.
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
     * Whether the daemon answers and accepts the saved token, which a computer's start may have
     * left out of step. Also updates [state].
     */
    suspend fun verify(): Boolean = io {
        client.ping() == buildId() && runCatching { client.status() }.isSuccess && refresh()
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
        try {
            io { launch(keepRunning) }
        } finally {
            // A cancelled start must not leave the state at Starting.
            _state.update {
                if (it.availability == RecorderAvailability.Starting) RecorderState(availabilityAtRest()) else it
            }
        }
    }

    /** Stops the daemon, for "Turn off call recording". */
    suspend fun shutDown() = io {
        runCatching { directory.mkdirs() }
        File(directory, STOPPED_MARKER).writeText(System.currentTimeMillis().toString())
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

                    ForwardingStatus.Active -> {
                        // Switched back on, by Parlo or by the user.
                        setCarrierBackupOff(false)
                        ForwardingState.Active(reply.number, reply.timerSeconds)
                    }
                }
            },
            onFailure = { ForwardingState.Unavailable },
        )
    }

    /** Sets how long the carrier lets a call ring before forwarding it; [seconds] is 5 to 30 in steps of 5. */
    suspend fun setNoReplyTimer(seconds: Int): Boolean = io {
        val done = seconds in CarrierVoicemail.TIMER_SECONDS &&
            runCatching { client.setForwarding(seconds).ok }.getOrDefault(false)
        if (done) setCarrierBackupOff(false)
        done
    }

    /** Switches off the carrier's forwarding of unanswered calls. */
    suspend fun disableNoReplyForwarding(): Boolean = io {
        val done = runCatching { client.setForwarding(0).ok }.getOrDefault(false)
        if (done) setCarrierBackupOff(true)
        done
    }

    private val _carrierBackupOff = MutableStateFlow(File(directory, CARRIER_OFF_MARKER).isFile)

    /**
     * True once the user switched the carrier's no-answer forwarding off through Parlo, until it is
     * back on. Then a call nobody answers while the recorder is stopped is not answered by anyone.
     */
    val carrierBackupOff: StateFlow<Boolean> = _carrierBackupOff.asStateFlow()

    private fun setCarrierBackupOff(off: Boolean) {
        // The carrier has already changed, so the in-memory value follows it even if the marker
        // can't be written; it would only be stale after a restart.
        runCatching {
            val marker = File(directory, CARRIER_OFF_MARKER)
            if (off) {
                directory.mkdirs()
                marker.writeText(System.currentTimeMillis().toString())
            } else {
                marker.delete()
            }
        }.onFailure { Log.w(TAG, "Could not save the carrier voicemail marker", it) }
        _carrierBackupOff.value = off
    }

    /** Whether the user switched the recorder off on purpose, so it being down is not a problem. */
    fun isStoppedByUser(): Boolean = File(directory, STOPPED_MARKER).isFile

    private fun clearStoppedByUser() {
        File(directory, STOPPED_MARKER).delete()
    }

    fun isPaired(): Boolean = File(directory, PAIRED_MARKER).isFile && AdbKey.exists(directory)

    /**
     * The script a computer's `adb shell` runs to start the daemon over USB. The token it carries
     * is the one already saved when that is valid, so reading the script again, or reading it
     * without running it, never strands a running daemon; a new token is made only when none is
     * saved. It is saved where [DaemonClient] looks, so the app can talk to the daemon the script
     * starts.
     */
    internal fun usbStartScript(): String = synchronized(tokenLock) {
        val token = savedToken() ?: Protocol.newToken().also(::saveToken)
        watchForDaemon()
        launchCommand(token) + "\n"
    }

    /** The saved token, or null when there is none or it is damaged. */
    private fun savedToken(): String? = runCatching {
        tokenFile.readText().trim().also { Protocol.tokenBytes(it) }
    }.getOrNull()?.takeIf { it.length == TOKEN_LENGTH }

    /** Writes to a temporary file and renames it, so a reader never sees half a token. */
    private fun saveToken(token: String) {
        directory.mkdirs()
        val temporary = File(directory, "token.tmp")
        temporary.writeText(token)
        Files.move(temporary.toPath(), tokenFile.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }

    /** Notices a daemon started from outside the app, giving the script time to run. */
    private fun watchForDaemon() {
        watchJob?.cancel()
        watchJob = scope.launch {
            // The script first stops any older daemon, which would answer a poll made too early.
            delay(WATCH_FIRST_POLL_MILLIS)
            repeat(START_POLLS) {
                if (client.ping() == buildId()) {
                    // refresh leaves a launch that is in progress alone.
                    refresh()
                    return@launch
                }
                delay(START_POLL_MILLIS)
            }
        }
    }

    private fun launchCommand(token: String) = DaemonLaunch.command(context.applicationInfo.sourceDir, token, buildId())

    private suspend fun launch(keepRunning: Boolean): Boolean {
        val port = discovery.findConnectPort()
        if (port == null) {
            fail(RecorderProblem.WirelessDebuggingOff, RecorderAvailability.Stopped)
            return false
        }
        val token = Protocol.newToken()
        val launched = runCatching {
            AdbConnection.open(LOOPBACK, port, key).use { adb ->
                synchronized(tokenLock) { saveToken(token) }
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
                clearStoppedByUser()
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
        const val STOPPED_MARKER = "stopped"
        const val CARRIER_OFF_MARKER = "carrier_off"
        const val START_POLLS = 20
        const val START_POLL_MILLIS = 250L
        const val WATCH_FIRST_POLL_MILLIS = 1_000L
        const val TOKEN_LENGTH = 64
    }
}
