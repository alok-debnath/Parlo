package io.github.alokdebnath.parlo.core.recorder

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import android.telecom.TelecomManager
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.adb.AdbConnection
import io.github.alokdebnath.parlo.core.adb.AdbDiscovery
import io.github.alokdebnath.parlo.core.adb.AdbKey
import io.github.alokdebnath.parlo.core.adb.AdbPairing
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.RecorderMode
import io.github.alokdebnath.parlo.recorder.daemon.AnswerRequest
import io.github.alokdebnath.parlo.recorder.daemon.AnswerStatus
import io.github.alokdebnath.parlo.recorder.daemon.DaemonStatus
import io.github.alokdebnath.parlo.recorder.daemon.Fault
import io.github.alokdebnath.parlo.recorder.daemon.ForwardingStatus
import io.github.alokdebnath.parlo.recorder.daemon.HandoffRequest
import io.github.alokdebnath.parlo.recorder.daemon.Protocol
import io.github.alokdebnath.parlo.recorder.daemon.StopResult
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Whether calls can be recorded right now. */
enum class RecorderAvailability {
    /** No way to start the recorder has been set up yet (or the chosen one is still being set up). */
    NotSetUp,

    /** Set up, but the recorder process isn't running (after a reboot, or not started yet). */
    Stopped,

    Starting,

    Running,
    ;

    /** Set up but down: calls are not recorded, and the app says so and offers to resume. */
    val isPaused: Boolean get() = this == Stopped
}

data class RecorderState(
    val availability: RecorderAvailability = RecorderAvailability.NotSetUp,
    /** The last problem, for Settings to show. */
    val problem: RecorderProblem? = null,
    /** How the recorder is started; null until the user picks a way. */
    val route: RecorderRoute? = null,
    /** True once [route] has started the recorder, so the recorder being down is a pause. */
    val setUp: Boolean = false,
    /**
     * The way that worked before the user switched to [route], while [route] isn't set up yet. It
     * keeps starting the recorder (after a restart, for a call) until [route] has worked once.
     */
    val previousRoute: RecorderRoute? = null,
    /**
     * Parlo can switch wireless debugging on itself and start the recorder again after a restart
     * (paired, and holding `WRITE_SECURE_SETTINGS`), so a paused recorder resumes without the user.
     */
    val selfRecovers: Boolean = false,
) {
    /** The way that starts the recorder for calls: [route] once set up, else [previousRoute]. */
    val workingRoute: RecorderRoute? get() = if (setUp) route else previousRoute
}

/** What a background recovery found, for the caller to schedule from. */
enum class BackgroundRecovery {
    /** Running, or nothing Parlo can do alone, or a failure no retry will fix. */
    Done,

    /** Needs Wi-Fi first. */
    WaitForWifi,

    /** Timed out or lost the connection; worth another try later. */
    Failed,
}

/** Why setting up or starting the recorder failed, each with its own explanation in the UI. */
enum class RecorderProblem {
    PairingDialogNotFound,
    WrongCode,
    WirelessDebuggingOff,
    NotAuthorised,
    DaemonDidNotStart,
    UsbDebuggingOff,

    /** The root app refused Parlo, or `su` is gone. */
    RootDenied,

    /** The root app's prompt got no answer in time. */
    RootTimedOut,

    ShizukuNotRunning,
    ShizukuNoPermission,

    /** "Deny and don't ask again" in Shizuku's prompt: only Shizuku's app can allow Parlo now. */
    ShizukuDeniedForGood,

    /** This way is started from a computer; the phone can't start it alone. */
    NeedsComputer,
}

/**
 * Sets up and runs the recorder daemon: starts it from Parlo's own APK with the rights it needs,
 * through the [RecorderRoute] the user chose (root, Shizuku, wireless debugging or a computer), and
 * gives the rest of the app [DaemonClient] access to it.
 *
 * Calls that suspend run on the IO dispatcher, so they are safe from the main thread. The constructor,
 * [isPaired] and [usbStartScript] read a few small marker files and so block briefly.
 */
@Singleton
class RecorderManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {
    private val directory = File(context.noBackupFilesDir, "recorder")
    private val tokens = TokenStore(directory)
    private val discovery by lazy { AdbDiscovery(context) }
    private val client = DaemonClient(tokens)
    private val launchLock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tokenLock = Any()

    // Set from binder threads; guarded by tokenLock.
    private var watchJob: Job? = null

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<RecorderState> = _state.asStateFlow()

    /** Set when the root app said no this session; asking again clears it. */
    @Volatile private var rootRefused = false

    private val key by lazy { AdbKey.loadOrCreate(directory) }

    /**
     * Checks whether the daemon is up and current, and updates [state]. A daemon left over from
     * before an app update is asked to hand over to this build's, so an update needs no help
     * from the user; that is tried again at most every [UPGRADE_RETRY_MILLIS] when it fails.
     */
    suspend fun refresh(): Boolean {
        closeLeftoverWirelessDebugging()
        if (refreshOnce()) return true
        val stale = io { client.probe()?.isStale(buildId) == true }
        if (!stale || System.currentTimeMillis() < upgradeRetryAt) return false
        return launchLock.withLock { refreshOnce() || upgradeStale() == UpgradeOutcome.Upgraded }
    }

    /**
     * Whether this build's daemon answers. The first answer under a token is also checked with an
     * authenticated request: a daemon whose token the app doesn't hold (a handover or a computer's
     * start that went wrong) answers pings but can't record, and counts as not running, so a
     * start replaces it.
     */
    private suspend fun refreshOnce(): Boolean = io {
        var running = client.ping() == buildId
        if (running && verifiedGeneration != tokens.generation) running = authenticates()
        publishRunning(running)
        releaseStrandedMute(daemonRuns = running)
        running
    }

    @Volatile private var verifiedGeneration = -1

    private fun canWriteSecureSettings() =
        context.checkSelfPermission(WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /**
     * Whether mDNS finds wireless debugging's port without the system's device picker: always
     * before Android 17, from then on with `ACCESS_LOCAL_NETWORK`, which the recorder grants.
     */
    private fun holdsLocalNetwork() = Build.VERSION.SDK_INT < ANDROID_17 ||
        context.checkSelfPermission(ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

    /** The "Restart recording by itself" setting, kept current from [settings]; null until the user decides. */
    @Volatile private var restartSetting: Boolean? = null

    private fun wantsSecureSettings(route: RecorderRoute?) = wantsSecureSettings(
        route,
        restartSetting,
        supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
        paired = isPaired(),
    )

    private fun selfRecoversFor(route: RecorderRoute?) =
        selfRecovers(wantsSecureSettings(route), canWriteSecureSettings(), globalSetting(Settings.Global.ADB_ENABLED))

    init {
        scope.launch {
            settings.recordingSettings.map { it.restartByItself }.distinctUntilChanged().collect {
                restartSetting = it
                _state.update { state -> state.copy(selfRecovers = selfRecoversFor(state.workingRoute)) }
                syncSecureSettings()
            }
        }
    }

    /**
     * Makes Parlo's `WRITE_SECURE_SETTINGS`, and on Android 17+ its `ACCESS_LOCAL_NETWORK`, match
     * what the user allows: granted only while "Restart recording by itself" is on for a way that
     * can use them, revoked otherwise (also when the user moves to root or Shizuku). Only the
     * recorder, which runs as the shell user, can change them, so it waits for a running recorder;
     * it takes no lock and never blocks a start. Revoking local network access ends Parlo's
     * process, so that waits for [LocalNetworkReleaseWorker], while Parlo is out of sight.
     */
    suspend fun syncSecureSettings() = io {
        val want = wantsSecureSettings(_state.value.route)
        if (want != canWriteSecureSettings()) {
            if (!runCatching { client.setSecureSettings(want) }.getOrDefault(false)) return@io
            _state.update { it.copy(selfRecovers = selfRecoversFor(it.workingRoute)) }
        }
        if (Build.VERSION.SDK_INT < ANDROID_17) return@io
        when {
            want && !holdsLocalNetwork() -> runCatching { client.setLocalNetwork(true) }
            !want && holdsLocalNetwork() -> LocalNetworkReleaseWorker.enqueue(context)
        }
    }

    /**
     * Takes back local network access the user no longer allows, when that can't disturb them:
     * Parlo is out of sight and no call is under way, as revoking ends Parlo's process. True when
     * nothing is left to do; false to try again later.
     */
    internal suspend fun releaseLocalNetwork(): Boolean = io {
        if (Build.VERSION.SDK_INT < ANDROID_17 || !holdsLocalNetwork()) return@io true
        if (wantsSecureSettings(_state.value.route)) return@io true
        if (appVisible() || inCall()) return@io false
        runCatching { client.setLocalNetwork(false) }.getOrDefault(false)
    }

    private fun appVisible(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }

    /** Whether a call is under way; true when it can't be told, so nothing is revoked mid-call. */
    @SuppressLint("MissingPermission") // The default phone app may ask; anything else gets the fallback.
    private fun inCall(): Boolean =
        runCatching { context.getSystemService(TelecomManager::class.java).isInCall }.getOrDefault(true)

    /** True when the daemon accepts a saved token (a pending one then becomes the current one). */
    private fun authenticates(): Boolean = runCatching { client.status() }.isSuccess.also {
        if (it) verifiedGeneration = tokens.generation
    }

    @Volatile private var upgradeRetryAt = 0L

    /**
     * Has a stale daemon start this build's in its place (see [upgradeStaleDaemon]). The new token
     * is saved as pending before the old daemon, which knows the old one, is asked, and becomes
     * the current one when the new daemon accepts it. Needs [launchLock]. From the daemon's
     * agreement until the new one answers, which takes a second or so, requests to start a
     * recording are refused (Busy) or find nothing; [CallRecorder] retries once for that.
     */
    private suspend fun upgradeStale(): UpgradeOutcome = io {
        val newToken = Protocol.newToken()
        val request = HandoffRequest(context.applicationInfo.sourceDir, newToken, buildId)
        val outcome = try {
            upgradeStaleDaemon(
                probe = client::probe,
                buildId = buildId,
                handOff = {
                    _state.update { it.copy(availability = RecorderAvailability.Starting, problem = null) }
                    if (!tokens.savePending(newToken)) {
                        HandoffResult.Failed
                    } else {
                        client.handoff(request).also {
                            // After a broken connection the successor may have started with this token.
                            if (it == HandoffResult.Busy || it == HandoffResult.Unsupported ||
                                it == HandoffResult.Failed
                            ) {
                                tokens.dropPending()
                            }
                        }
                    }
                },
                awaitNew = {
                    launching = null
                    awaitDaemon()
                },
            )
        } finally {
            endStarting()
        }
        if (outcome != UpgradeOutcome.NotStale) {
            upgradeRetryAt =
                if (outcome == UpgradeOutcome.Upgraded) 0 else System.currentTimeMillis() + UPGRADE_RETRY_MILLIS
        }
        outcome
    }

    /** A start that ended, or was cancelled, must not leave the state at Starting. */
    private fun endStarting() = _state.update {
        if (it.availability == RecorderAvailability.Starting) it.copy(availability = availabilityAtRest()) else it
    }

    /** Also finds a daemon the app did not start (from a computer), so the screen shows it. */
    private fun publishRunning(running: Boolean) = _state.update {
        if (it.availability == RecorderAvailability.Starting) {
            it
        } else {
            it.copy(
                availability = if (running) RecorderAvailability.Running else availabilityAtRest(),
                selfRecovers = selfRecoversFor(it.workingRoute),
            )
        }
    }

    /**
     * Whether the daemon answers and accepts the saved token, which a computer's start may have
     * left out of step. Also updates [state].
     */
    suspend fun verify(): Boolean = io {
        (client.ping() == buildId && runCatching { client.status() }.isSuccess).also { if (it) publishRunning(true) }
    }

    /**
     * Pairs using the code shown in Developer options → Wireless debugging → Pair device with
     * pairing code. That dialog must be open, because only then does adbd listen for pairing.
     * [knownPort] is the port the dialog shows, when the caller could read it; without it, or when
     * pairing on it fails, the port is found through mDNS.
     */
    suspend fun pair(code: String, knownPort: Int? = null): Boolean = io {
        val port = knownPort ?: discovery.findPairingPort()
        if (port == null) {
            fail(RecorderProblem.PairingDialogNotFound)
            return@io false
        }
        var paired = runCatching { AdbPairing.pair(LOOPBACK, port, code.trim(), key, deviceName()) }
        if (paired.isFailure && knownPort != null) {
            val found = discovery.findPairingPort(RETRY_DISCOVERY_MILLIS)
            if (found != null && found != knownPort) {
                paired = runCatching { AdbPairing.pair(LOOPBACK, found, code.trim(), key, deviceName()) }
            }
        }
        if (paired.isFailure) {
            Log.w(TAG, "Pairing failed", paired.exceptionOrNull())
            fail(RecorderProblem.WrongCode)
            return@io false
        }
        mark(PAIRED_MARKER)
        _state.update { it.copy(problem = null) }
        scope.launch { syncSecureSettings() }
        true
    }

    /** The way [start] is launching the daemon through; read when the daemon answers. */
    @Volatile
    private var launching: RecorderRoute? = null

    /**
     * Starts the daemon if it isn't already running, through the way that works (during a switch,
     * the previous way). Over wireless debugging with [keepRunning], it then switches wireless
     * debugging off, which only happens while USB debugging keeps adbd (and so the daemon) alive;
     * the user's recording mode says whether to.
     */
    suspend fun ensureRunning(): Boolean = launchLock.withLock {
        if (refreshOnce()) return@withLock true
        when (upgradeStale()) {
            UpgradeOutcome.Upgraded -> return@withLock true

            // Starting another daemon would end the recording the old one is making.
            UpgradeOutcome.Busy -> return@withLock false

            else -> Unit
        }
        val state = _state.value
        io { start(state.workingRoute ?: state.route) }
    }

    /**
     * For the setup guide: starts the daemon through the chosen way even if one started another way
     * is running, so the way is proven to work (and replaces that daemon). [connectPort] is wireless
     * debugging's port when the caller read it from Settings, which spares an mDNS search (on
     * Android 17, a device picker, until the recorder has granted local network access).
     */
    suspend fun startForSetup(connectPort: Int? = null): Boolean = launchLock.withLock {
        if (refreshOnce() && _state.value.setUp) return@withLock true
        io {
            // Setup scripts replace the running process, even if it is recording.
            if (runCatching { client.status().recordingId }.getOrNull() != null) return@io false
            start(_state.value.route, connectPort)
        }
    }

    private suspend fun keepRunning() = settings.recordingSettings.first().mode == RecorderMode.KeepRunning

    private suspend fun start(way: RecorderRoute?, connectPort: Int? = null): Boolean {
        var route = way ?: RecorderRoute.WirelessDebugging
        // A computer's start can't repeat itself, but a phone paired for wireless debugging can.
        if (route == RecorderRoute.Computer && selfRecoversFor(route)) route = RecorderRoute.WirelessDebugging
        if (route == RecorderRoute.Computer) {
            fail(RecorderProblem.NeedsComputer)
            return false
        }
        if (route == RecorderRoute.WirelessDebugging && !isPaired()) {
            fail(RecorderProblem.NotAuthorised)
            return false
        }
        _state.update { it.copy(availability = RecorderAvailability.Starting, problem = null) }
        launching = route
        return try {
            io {
                when (route) {
                    RecorderRoute.Root -> launchAsRoot()
                    RecorderRoute.Shizuku -> launchThroughShizuku()
                    else -> launchOverWirelessDebugging(route, keepRunning(), connectPort)
                }
            }.also { started -> if (started) scope.launch { syncSecureSettings() } }
        } finally {
            launching = null
            endStarting()
        }
    }

    /**
     * Picks how the recorder is started; null goes back to choosing. Switching away from a way
     * that works keeps that way as [RecorderState.previousRoute]: it goes on starting the
     * recorder, after a restart too, until the new way has started it once. Picking it again
     * goes straight back to it.
     */
    suspend fun chooseRoute(route: RecorderRoute?) = io {
        val current = _state.value
        if (route == current.route) return@io
        val previous = current.workingRoute
        saveRoute(route)
        if (route != null && route == previous) {
            savePreviousRoute(null)
            markSetUp()
            _state.update { it.copy(problem = null) }
        } else {
            unmark(SET_UP_MARKER)
            savePreviousRoute(previous)
            _state.update { it.copy(setUp = false, problem = null) }
        }
        refresh()
        // Moving to root or Shizuku takes the permission back; wireless debugging may need it.
        scope.launch { syncSecureSettings() }
    }

    /**
     * Asks the root app for root (its prompt appears the first time). True when allowed; the
     * answer is remembered, and [state]'s problem says why not.
     */
    suspend fun requestRootAccess(): Boolean = io {
        when (RootShell.requestAccess()) {
            is RootResult.Done -> {
                rootRefused = false
                mark(ROOT_MARKER)
                _state.update { it.copy(problem = null) }
                true
            }

            RootResult.Refused -> {
                onRootRefused()
                fail(RecorderProblem.RootDenied)
                false
            }

            RootResult.TimedOut -> {
                fail(RecorderProblem.RootTimedOut)
                false
            }
        }
    }

    private fun onRootRefused() {
        rootRefused = true
        unmark(ROOT_MARKER)
    }

    /** Shows Shizuku's permission prompt; [state]'s problem says why when it isn't granted. */
    suspend fun requestShizukuPermission(): Boolean {
        val result = ShizukuShell.requestPermission()
        when (result) {
            ShizukuPermissionResult.Granted -> _state.update { it.copy(problem = null) }
            ShizukuPermissionResult.Denied -> fail(RecorderProblem.ShizukuNoPermission)
            ShizukuPermissionResult.DeniedForGood -> fail(RecorderProblem.ShizukuDeniedForGood)
            ShizukuPermissionResult.NotRunning -> fail(RecorderProblem.ShizukuNotRunning)
        }
        return result == ShizukuPermissionResult.Granted
    }

    /** Clears the last problem, when the user starts over on a step. */
    fun clearProblem() {
        _state.update { it.copy(problem = null) }
    }

    /**
     * Whether the chosen way should start the recorder without the user: it starts by itself
     * (root, Shizuku), or Parlo can switch wireless debugging on itself ([RecorderState.selfRecovers]),
     * and has worked before.
     */
    fun wantsAutoStart(): Boolean {
        val state = _state.value
        return state.workingRoute?.startsByItself() == true || selfRecoversFor(state.workingRoute)
    }

    /**
     * One background attempt to bring the recorder back after a restart or a dead adbd: no UI,
     * and for wireless debugging only on Wi-Fi. Says what the caller should schedule next; a
     * start that failed for a reason a retry won't fix (not authorised, say) is [BackgroundRecovery.Done].
     */
    suspend fun recoverInBackground(): BackgroundRecovery {
        if (refresh()) return BackgroundRecovery.Done
        val route = _state.value.workingRoute ?: return BackgroundRecovery.Done
        val step = if (route.startsByItself()) {
            RecoveryStep.Go
        } else {
            recoveryStep(selfRecoversFor(route), wifiConnected())
        }
        return when {
            step == RecoveryStep.WaitForWifi -> BackgroundRecovery.WaitForWifi
            step == RecoveryStep.Unavailable || ensureRunning() -> BackgroundRecovery.Done
            _state.value.problem.worthRetrying() -> BackgroundRecovery.Failed
            else -> BackgroundRecovery.Done
        }
    }

    /** What the setup guide decides from; reads system settings and pings the daemon, so not on the main thread. */
    suspend fun setupFacts(): SetupFacts = io {
        // Verified, not just pinged: a daemon whose token is out of step can't record.
        val running = verify() && _state.value.setUp
        SetupFacts(
            developerOptionsOn = globalSetting(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED),
            usbDebuggingOn = globalSetting(Settings.Global.ADB_ENABLED),
            wirelessDebuggingOn = globalSetting(ADB_WIFI_ENABLED),
            wifiConnected = wifiConnected(),
            wirelessDebuggingSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
            paired = isPaired(),
            root = rootState(),
            shizuku = ShizukuShell.state(context),
            running = running,
        )
    }

    /** Whether Shizuku's service is up, for the paused notice's next step. */
    val shizukuRunning: StateFlow<Boolean> get() = ShizukuShell.running

    private fun rootState(): RootState = when {
        File(directory, ROOT_MARKER).isFile -> RootState.Granted
        rootRefused -> RootState.Denied
        RootShell.looksRooted(context) -> RootState.Present
        else -> RootState.Absent
    }

    private fun globalSetting(name: String): Boolean =
        runCatching { Settings.Global.getInt(context.contentResolver, name, 0) == 1 }.getOrDefault(false)

    private fun wifiConnected(): Boolean = runCatching {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }.getOrDefault(false)

    /** The daemon's answer, [Fault.None] on success; null when the daemon could not be reached. */
    internal suspend fun startRecording(id: String): Fault? {
        // Setup checks for an active recording before replacing the process. Don't let
        // START slip between that check and the launch script, or wait here past hangup.
        if (!launchLock.tryLock()) return Fault.Busy
        return try {
            io { runCatching { client.start(id) }.getOrNull() }
        } finally {
            launchLock.unlock()
        }
    }

    internal suspend fun stopRecording(): StopResult? = io {
        runCatching { client.stop() }.getOrNull()?.also { unmark(MUTE_MARKER) }
    }

    internal suspend fun status(): DaemonStatus? = io { runCatching { client.status(timeout = 2_000) }.getOrNull() }

    /**
     * The daemon's answer, [Fault.None] on success; null when the daemon could not be reached,
     * which may be a lost reply after it muted the call. The mute is noted first, so a daemon that
     * dies mid-message can't leave the call silent for good: see [releaseStrandedMute].
     */
    internal suspend fun startAnswering(request: AnswerRequest): Fault? = io {
        mark(MUTE_MARKER)
        val fault = runCatching { client.answer(request) }.getOrNull()
        if (fault != null && fault != Fault.None) unmark(MUTE_MARKER)
        fault
    }

    /**
     * The call is muted by the daemon during a message and unmuted when it ends or exits. A daemon
     * killed without warning can't, so while the mute is noted and no daemon runs, the app tries to
     * unmute (a default phone app may not be allowed to; then the next daemon start does it).
     */
    private fun releaseStrandedMute(daemonRuns: Boolean) {
        if (!File(directory, MUTE_MARKER).isFile) return
        val audio = context.getSystemService(AudioManager::class.java)
        if (!audio.isStreamMute(AudioManager.STREAM_VOICE_CALL)) {
            unmark(MUTE_MARKER)
        } else if (!daemonRuns && client.probe() == null) {
            runCatching { audio.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, AudioManager.ADJUST_UNMUTE, 0) }
            if (!audio.isStreamMute(AudioManager.STREAM_VOICE_CALL)) unmark(MUTE_MARKER)
        }
    }

    /** The daemon's answer; null when it could not be reached or does not know the command. */
    internal suspend fun listen(on: Boolean): Fault? = io { runCatching { client.listen(on) }.getOrNull() }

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
            if (off) mark(CARRIER_OFF_MARKER) else unmark(CARRIER_OFF_MARKER)
        }.onFailure { Log.w(TAG, "Could not save the carrier voicemail marker", it) }
        _carrierBackupOff.value = off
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
        val token = tokens.currentOrNew()
        watchForDaemon()
        launchCommand(token) + "\n"
    }

    /** Records [name] as true, with the time it became so. */
    private fun mark(name: String) {
        directory.mkdirs()
        File(directory, name).writeText(System.currentTimeMillis().toString())
    }

    private fun unmark(name: String) {
        File(directory, name).delete()
    }

    /** A new token, saved where [DaemonClient] looks, for the daemon about to be launched. */
    private fun newSavedToken(): String = tokens.newCurrent()

    /** Notices a daemon started from outside the app, giving the script time to run. */
    private fun watchForDaemon() {
        watchJob?.cancel()
        watchJob = scope.launch {
            // The script first stops any older daemon, which would answer a poll made too early.
            delay(WATCH_FIRST_POLL_MILLIS)
            repeat(START_POLLS) {
                if (client.ping() == buildId && authenticates()) {
                    // A computer's start is how the Computer way is set up; with no way chosen
                    // yet, it is the way in use.
                    val route = _state.value.route
                    if (route == null || route == RecorderRoute.Computer) {
                        if (route == null) saveRoute(RecorderRoute.Computer)
                        markSetUp()
                    }
                    // refresh leaves a launch that is in progress alone.
                    refresh()
                    return@launch
                }
                delay(START_POLL_MILLIS)
            }
        }
    }

    private fun launchCommand(token: String) = DaemonLaunch.command(context.applicationInfo.sourceDir, token, buildId)

    /**
     * Switches wireless debugging on when it is off and Parlo may ([selfRecoversFor]; on Wi-Fi). True
     * when it did; the opening is noted first, so a start that dies halfway can't leave it open for
     * good: see [closeLeftoverWirelessDebugging].
     */
    private fun turnOnWirelessDebugging(route: RecorderRoute): Boolean {
        if (globalSetting(ADB_WIFI_ENABLED) || !selfRecoversFor(route) || !wifiConnected()) return false
        mark(WIRELESS_OPENED_MARKER)
        val on = runCatching { Settings.Global.putInt(context.contentResolver, ADB_WIFI_ENABLED, 1) }
            .onFailure { Log.w(TAG, "Could not switch wireless debugging on", it) }
            .getOrDefault(false)
        if (!on) unmark(WIRELESS_OPENED_MARKER)
        return on
    }

    /** Closes wireless debugging that Parlo opened, and forgets that it did. */
    private fun closeWirelessDebugging() {
        runCatching { Settings.Global.putInt(context.contentResolver, ADB_WIFI_ENABLED, 0) }
        unmark(WIRELESS_OPENED_MARKER)
    }

    /**
     * Closes wireless debugging that Parlo opened for a start that never finished (the app was
     * killed, say), once no start is under way and closing can't end a running recorder.
     */
    private suspend fun closeLeftoverWirelessDebugging() = io {
        if (!File(directory, WIRELESS_OPENED_MARKER).isFile || !launchLock.tryLock()) return@io
        try {
            val leftover = isLeftoverWindow(
                turnedOnByParlo = true,
                launchInFlight = launching != null,
                recorderRuns = client.ping() != null,
                usbDebuggingOn = globalSetting(Settings.Global.ADB_ENABLED),
            )
            if (leftover) closeWirelessDebugging()
        } finally {
            launchLock.unlock()
        }
    }

    /**
     * Starts the daemon over wireless debugging, switching it on first when Parlo may. Whatever
     * happens (even cancellation), a window Parlo opened is closed again at the end: USB debugging
     * is on then ([selfRecovers]), so closing it doesn't end the recorder. A window the user had
     * open is closed through the recorder in the keep-running mode, as before.
     */
    private suspend fun launchOverWirelessDebugging(
        route: RecorderRoute,
        keepRunning: Boolean,
        connectPort: Int? = null,
    ): Boolean {
        val turnedOn = turnOnWirelessDebugging(route)
        var launched = false
        try {
            launched = launchOverOpenWirelessDebugging(turnedOn, connectPort.takeUnless { turnedOn })
        } finally {
            withContext(NonCancellable) {
                when (wirelessDebuggingAfter(turnedOn, keepRunning)) {
                    WirelessDebuggingAfter.CloseItself -> closeWirelessDebugging()

                    WirelessDebuggingAfter.OffThroughRecorder ->
                        if (launched && !runCatching { client.wirelessDebuggingOff() }.getOrDefault(false)) {
                            _state.update { it.copy(problem = RecorderProblem.UsbDebuggingOff) }
                        }

                    WirelessDebuggingAfter.LeaveOn -> Unit
                }
            }
        }
        return launched
    }

    /**
     * [justTurnedOn]: adbd is still starting its wireless service, so the port takes longer to appear.
     * [knownPort] is tried first when given; if it doesn't take a connection, the port is searched for.
     */
    private suspend fun launchOverOpenWirelessDebugging(justTurnedOn: Boolean, knownPort: Int? = null): Boolean {
        val known = knownPort?.let { port -> runCatching { AdbConnection.open(LOOPBACK, port, key) }.getOrNull() }
        val port = when {
            known != null -> knownPort
            justTurnedOn -> discovery.findConnectPort(WIRELESS_START_MILLIS)
            else -> discovery.findConnectPort()
        }
        if (port == null) {
            fail(RecorderProblem.WirelessDebuggingOff, availabilityAtRest())
            return false
        }
        val launched = runCatching {
            (known ?: AdbConnection.open(LOOPBACK, port, key)).use { adb ->
                replaceOtherDaemon()
                adb.exec(launchCommand(newSavedToken()))
            }
        }
        if (launched.isFailure) {
            Log.w(TAG, "Could not launch the recorder", launched.exceptionOrNull())
            fail(RecorderProblem.NotAuthorised, availabilityAtRest())
            return false
        }
        return awaitDaemon()
    }

    /** Runs the start script through `su`; the daemon then runs as root, which may record calls too. */
    private suspend fun launchAsRoot(): Boolean {
        // A denied su leaves the previous daemon alive. Keep its token until the new
        // process proves it received the replacement, just as for a handoff.
        val token = tokens.prepareReplacement()
        if (token == null) {
            fail(RecorderProblem.DaemonDidNotStart, availabilityAtRest())
            return false
        }
        return when (RootShell.run(launchCommand(token), ROOT_START_TIMEOUT_MILLIS)) {
            is RootResult.Done -> {
                rootRefused = false
                awaitDaemon(expectedToken = token)
            }

            RootResult.Refused -> {
                tokens.dropPending()
                onRootRefused()
                fail(RecorderProblem.RootDenied, availabilityAtRest())
                false
            }

            RootResult.TimedOut -> {
                fail(RecorderProblem.RootTimedOut, availabilityAtRest())
                false
            }
        }
    }

    /** Runs the start script in a shell Shizuku starts, as the shell user or root. */
    private suspend fun launchThroughShizuku(): Boolean {
        when (ShizukuShell.state(context)) {
            ShizukuState.Ready -> Unit

            ShizukuState.NoPermission -> {
                fail(RecorderProblem.ShizukuNoPermission, availabilityAtRest())
                return false
            }

            else -> {
                fail(RecorderProblem.ShizukuNotRunning, availabilityAtRest())
                return false
            }
        }
        replaceOtherDaemon()
        if (!ShizukuShell.run(launchCommand(newSavedToken()), SHIZUKU_START_TIMEOUT_MILLIS)) {
            fail(RecorderProblem.ShizukuNotRunning, availabilityAtRest())
            return false
        }
        return awaitDaemon()
    }

    /**
     * Asks a daemon started another way (or by an older build) to go, once the new way is known to
     * be able to start one: a shell-user start can't stop a daemon root started, and its port
     * would stay taken. Root's own script stops any daemon, so it needs none of this.
     */
    private fun replaceOtherDaemon() {
        if (client.isAnswering()) client.quit()
    }

    /**
     * Waits for a just-launched daemon to answer, then records that the chosen way works, unless
     * the user picked another way meanwhile.
     */
    private suspend fun awaitDaemon(expectedToken: String? = null): Boolean {
        val route = launching
        repeat(START_POLLS) {
            delay(START_POLL_MILLIS)
            if (client.ping() != buildId || !authenticates()) return@repeat
            if (expectedToken == null || tokens.current() == expectedToken) {
                // Only the way being set up proves itself; a start through the previous way doesn't.
                if (route != null && _state.value.route == route) markSetUp()
                _state.update { it.copy(availability = RecorderAvailability.Running, problem = null) }
                return true
            }
        }
        Log.w(TAG, "The recorder did not answer after launch")
        fail(RecorderProblem.DaemonDidNotStart, availabilityAtRest())
        return false
    }

    private fun markSetUp() {
        if (!File(directory, SET_UP_MARKER).isFile) mark(SET_UP_MARKER)
        // The new way works, so the one it replaced is no longer needed.
        if (_state.value.previousRoute != null) savePreviousRoute(null)
        _state.update { if (it.setUp) it else it.copy(setUp = true) }
    }

    /** Saves the way kept working during a switch; null removes it. */
    private fun savePreviousRoute(route: RecorderRoute?) {
        val file = File(directory, PREVIOUS_ROUTE_FILE)
        if (route == null) {
            file.delete()
        } else {
            directory.mkdirs()
            file.writeText(route.name)
        }
        _state.update { it.copy(previousRoute = route) }
    }

    /** Saves the way; "none" is saved too (as an empty file), so it is never taken for a phone from before ways. */
    private fun saveRoute(route: RecorderRoute?) {
        directory.mkdirs()
        File(directory, ROUTE_FILE).writeText(route?.name.orEmpty())
        _state.update { it.copy(route = route) }
    }

    /**
     * Reads the saved way. Before ways could be chosen, pairing with wireless debugging was the
     * only one, so a phone paired then is set up for it.
     */
    private fun initialState(): RecorderState {
        // Older versions could stop the recorder on purpose and remembered it in this file.
        runCatching { File(directory, LEGACY_STOPPED_MARKER).delete() }
        val saved = runCatching { File(directory, ROUTE_FILE).readText().trim() }.getOrNull()
        var route = RecorderRoute.entries.firstOrNull { it.name == saved }
        if (saved == null && isPaired()) {
            route = RecorderRoute.WirelessDebugging
            runCatching {
                File(directory, ROUTE_FILE).writeText(route.name)
                mark(SET_UP_MARKER)
            }
        }
        val setUp = route != null && File(directory, SET_UP_MARKER).isFile
        val previous = if (setUp) {
            null
        } else {
            runCatching { File(directory, PREVIOUS_ROUTE_FILE).readText().trim() }.getOrNull()
                ?.let { name -> RecorderRoute.entries.firstOrNull { it.name == name } }
        }
        val availability = if (setUp ||
            previous != null
        ) {
            RecorderAvailability.Stopped
        } else {
            RecorderAvailability.NotSetUp
        }
        return RecorderState(
            availability = availability,
            route = route,
            setUp = setUp,
            previousRoute = previous,
            selfRecovers = selfRecoversFor(if (setUp) route else previous),
        )
    }

    /** Changes whenever Parlo is updated, so an update replaces the running daemon. */
    private val buildId: String by lazy {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        "${info.longVersionCode}-${info.lastUpdateTime}"
    }

    /** Stopped (a pause, with its notice) while some way can start the recorder; else not set up. */
    private fun availabilityAtRest() =
        if (_state.value.workingRoute != null) RecorderAvailability.Stopped else RecorderAvailability.NotSetUp

    private fun fail(problem: RecorderProblem, availability: RecorderAvailability = _state.value.availability) {
        _state.update { it.copy(availability = availability, problem = problem) }
    }

    private fun deviceName() = "Parlo (${Build.MODEL})"

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    private companion object {
        const val TAG = "RecorderManager"
        const val LOOPBACK = "127.0.0.1"
        const val PAIRED_MARKER = "paired"
        const val LEGACY_STOPPED_MARKER = "stopped"
        const val ROUTE_FILE = "route"
        const val SET_UP_MARKER = "set_up"
        const val PREVIOUS_ROUTE_FILE = "previous_route"
        const val ROOT_MARKER = "root_allowed"
        const val ADB_WIFI_ENABLED = "adb_wifi_enabled"
        const val WRITE_SECURE_SETTINGS = "android.permission.WRITE_SECURE_SETTINGS"
        const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
        const val ANDROID_17 = 37
        const val WIRELESS_OPENED_MARKER = "wireless_opened"
        const val WIRELESS_START_MILLIS = 20_000L
        const val RETRY_DISCOVERY_MILLIS = 5_000L
        const val ROOT_START_TIMEOUT_MILLIS = 30_000L
        const val SHIZUKU_START_TIMEOUT_MILLIS = 15_000L
        const val CARRIER_OFF_MARKER = "carrier_off"
        const val MUTE_MARKER = "call_muted"
        const val UPGRADE_RETRY_MILLIS = 30_000L
        const val START_POLLS = 20
        const val START_POLL_MILLIS = 250L
        const val WATCH_FIRST_POLL_MILLIS = 1_000L
    }
}
