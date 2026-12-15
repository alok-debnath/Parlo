package io.github.alokdebnath.parlo.feature.recorder.autopair

import android.Manifest
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What an automatic pairing is doing now, step by step, for the overlay and the setup guide. */
enum class AutoPairStage {
    OpeningSettings,
    TurningOnWireless,
    AllowingNetwork,
    OpeningPairing,
    ReadingCode,
    Pairing,
    StartingRecorder,
}

/** Why an automatic pairing stopped before the end. */
enum class AutoPairFailure {
    /** Settings didn't look like Parlo expects (another layout or language), or didn't respond in time. */
    SettingsNotRecognised,

    /** The pairing dialog opened, but no 6-digit code could be read from it. */
    CodeNotFound,

    /** The code was read, but pairing with it failed. */
    PairingFailed,

    /** Paired, but the recorder didn't start. The guide's own start step takes over. */
    RecorderDidNotStart,

    /** The user tapped Stop, or left Settings. */
    Stopped,
}

sealed interface AutoPairStatus {
    data object Idle : AutoPairStatus

    data class Running(val stage: AutoPairStage) : AutoPairStatus

    data object Done : AutoPairStatus

    data class Failed(val reason: AutoPairFailure) : AutoPairStatus
}

/** Whether Android still blocks Parlo's pairing helper behind "Allow restricted settings". */
enum class RestrictedSettings {
    /** Not blocked: never was (installed from a store, older Android), or the user allowed it. */
    Free,

    /** Blocked until the user allows restricted settings in App info. */
    Blocked,

    /** This Android doesn't say; installed from a file, so probably blocked until allowed. */
    Probably,
}

/** What [AutoPair.start] did. */
enum class AutoPairStart {
    /** The helper is on and has started. */
    Started,

    /** Parlo switched its helper on itself; it starts as soon as Android connects it. */
    Starting,

    /** The user has to switch the helper on in Accessibility first; pairing starts once they do. */
    NeedsHelper,
}

/**
 * Pairs Parlo with wireless debugging without the user typing the code: Parlo's accessibility
 * helper, [AutoPairService], opens Wireless debugging in Settings, switches it on if needed, opens
 * "Pair device with pairing code", reads the code and pairs.
 *
 * The helper only acts while a pairing asked for by the user is under way, only in Settings and
 * the system's "Allow wireless debugging on this network?" prompt, and switches itself off when
 * it's done (after a failure, once [IDLE_OFF_MILLIS] have passed without another try).
 */
@Singleton
class AutoPair @Inject constructor(@ApplicationContext private val context: Context) {
    private val _status = MutableStateFlow<AutoPairStatus>(AutoPairStatus.Idle)
    val status: StateFlow<AutoPairStatus> = _status.asStateFlow()

    private val _helperConnected = MutableStateFlow(false)

    /** True while Android has the helper connected, so it can start at once. */
    val helperConnected: StateFlow<Boolean> = _helperConnected.asStateFlow()

    @Volatile private var service: AutoPairService? = null

    /** When the user last asked to pair (elapsed realtime), so a helper switched on later knows to start. */
    @Volatile private var requestedAt = 0L

    val component: ComponentName get() = ComponentName(context, AutoPairService::class.java)

    /**
     * Starts pairing: at once when the helper is on, after switching it on when Parlo may write
     * secure settings, else once the user switches it on (within [REQUEST_VALID_MILLIS]).
     */
    fun start(): AutoPairStart {
        requestedAt = SystemClock.elapsedRealtime()
        service?.let {
            requestedAt = 0
            it.begin()
            return AutoPairStart.Started
        }
        if (enableItself()) {
            _status.value = AutoPairStatus.Running(AutoPairStage.OpeningSettings)
            return AutoPairStart.Starting
        }
        _status.value = AutoPairStatus.Idle
        return AutoPairStart.NeedsHelper
    }

    /** Stops a pairing under way; the helper switches itself off. */
    fun stop() {
        requestedAt = 0
        val helper = service
        if (helper != null) {
            helper.stop(AutoPairFailure.Stopped)
        } else if (_status.value is AutoPairStatus.Running) {
            _status.value = AutoPairStatus.Idle
        }
    }

    /**
     * After [AutoPairStart.Starting]: when Android hasn't connected the helper Parlo switched on,
     * forgets the start, so the user can switch it on themselves. True when it gave up.
     */
    fun giveUpWaitingForHelper(): Boolean {
        if (service != null || _status.value !is AutoPairStatus.Running) return false
        _status.value = AutoPairStatus.Idle
        return true
    }

    /** Forgets a finished or failed pairing, so the guide shows the step as it was. */
    fun clear() {
        if (_status.value !is AutoPairStatus.Running) _status.value = AutoPairStatus.Idle
    }

    /** Forgets a request the user moved on from (closing the guide), so turning the helper on later does nothing. */
    fun cancelRequest() {
        if (_status.value !is AutoPairStatus.Running) requestedAt = 0
    }

    /** Whether Parlo can switch its helper on itself, with no trip to Accessibility. */
    fun canEnableItself(): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /**
     * Whether Android blocks the helper behind "Allow restricted settings" (Android 13 and later,
     * for apps installed from a file). The app op behind it can only be read with a system
     * permission, so this is usually judged from how Parlo was installed: then only switching the
     * helper on shows that it was allowed.
     */
    fun restrictedSettings(): RestrictedSettings {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return RestrictedSettings.Free
        val mode = runCatching {
            context.getSystemService(AppOpsManager::class.java)
                .unsafeCheckOpNoThrow(RESTRICTED_SETTINGS_OP, Process.myUid(), context.packageName)
        }.getOrNull()
        return when (mode) {
            AppOpsManager.MODE_ALLOWED -> RestrictedSettings.Free
            AppOpsManager.MODE_ERRORED, AppOpsManager.MODE_IGNORED -> RestrictedSettings.Blocked
            else -> if (installedFromFile()) RestrictedSettings.Probably else RestrictedSettings.Free
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun installedFromFile(): Boolean = runCatching {
        val source = context.packageManager.getInstallSourceInfo(context.packageName).packageSource
        source == PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE ||
            source == PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE
    }.getOrDefault(false)

    /**
     * Adds the helper to the enabled accessibility services, keeping every other one, when Parlo
     * holds `WRITE_SECURE_SETTINGS` (granted by the recorder for restarting by itself).
     */
    private fun enableItself(): Boolean {
        if (!canEnableItself()) return false
        return runCatching {
            val resolver = context.contentResolver
            val current = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val services = current.split(':').filter { it.isNotBlank() }
            if (services.none { ComponentName.unflattenFromString(it) == component }) {
                val updated = (services + component.flattenToString()).joinToString(":")
                Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, updated)
            }
            Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        }.onFailure { Log.w(TAG, "Could not switch the pairing helper on", it) }.getOrDefault(false)
    }

    internal fun attach(service: AutoPairService) {
        this.service = service
        _helperConnected.value = true
    }

    internal fun detach(service: AutoPairService) {
        if (this.service !== service) return
        this.service = null
        _helperConnected.value = false
        if (_status.value is AutoPairStatus.Running) _status.value = AutoPairStatus.Failed(AutoPairFailure.Stopped)
    }

    /** Whether the user asked to pair recently enough for a helper that just connected to start. */
    internal fun takeRequest(): Boolean {
        val at = requestedAt
        requestedAt = 0
        return at != 0L && SystemClock.elapsedRealtime() - at < REQUEST_VALID_MILLIS
    }

    internal fun report(status: AutoPairStatus) {
        _status.value = status
    }

    internal companion object {
        const val TAG = "AutoPair"

        /** How long a request waits for the user to switch the helper on. */
        const val REQUEST_VALID_MILLIS = 10 * 60_000L

        /** How long a helper with nothing to do stays on before it switches itself off. */
        const val IDLE_OFF_MILLIS = 10 * 60_000L

        /** AppOpsManager.OPSTR_ACCESS_RESTRICTED_SETTINGS, which is hidden. */
        const val RESTRICTED_SETTINGS_OP = "android:access_restricted_settings"
    }
}
