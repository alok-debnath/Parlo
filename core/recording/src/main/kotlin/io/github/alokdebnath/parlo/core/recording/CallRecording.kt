package io.github.alokdebnath.parlo.core.recording

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** What bringing a paused recorder back takes, so a notice can offer the right next step. */
enum class ResumeAction {
    /** It starts by itself (root, or Shizuku while it runs); the notice only shows that it is starting. */
    StartsItself,

    /** One tap starts it, if the phone is ready (wireless debugging on). */
    TurnOn,

    /** It needs the user on the setup page (a computer, or Shizuku to be started). */
    OpenSetup,
}

/** The call being recorded right now. */
data class ActiveRecording(val callId: String, val startedAtMillis: Long)

/** Why a recording could not start or be saved; the screen that shows it picks the words. */
enum class RecordingProblem {
    RecorderNotRunning,
    CouldNotStart,

    /** The phone would not hand over the call audio. */
    AudioUnavailable,
    CouldNotFinish,

    /** The recording came out silent: this phone may not share call audio. */
    Silent,
    CouldNotCopy,
}

/**
 * Call recording as the rest of the app sees it.
 *
 * The full build binds the recorder (`core:recorder`), which runs as the shell user (or root),
 * started through root, Shizuku, wireless debugging or a computer. The Play build leaves that code out entirely and binds an implementation
 * that reports recording as unsupported, so nothing it ships touches ADB.
 */
interface CallRecording {
    /** False in builds without the recorder; the UI then hides recording. */
    val isSupported: Boolean

    val active: StateFlow<ActiveRecording?>

    /** Why the last recording could not start or be saved; null once one succeeds. */
    val lastError: StateFlow<RecordingProblem?>

    /** True when recording was set up but the recorder is not running now (after a restart, say). */
    val paused: Flow<Boolean>

    /** What [resume] can do for the way the recorder was set up. */
    val resumeAction: Flow<ResumeAction>

    /** Checks whether the recorder is running, so [paused] is current. */
    suspend fun refreshStatus()

    /**
     * Tries to start the recorder again with the user's chosen mode. False when that needs the
     * user (wireless debugging is off, say), so the UI should open the recording settings.
     */
    suspend fun resume(): Boolean

    /** Starts following calls in [scope]; the InCallService calls this. */
    fun attach(scope: CoroutineScope)

    /** The Record button: starts or stops recording [callId]. */
    fun toggle(callId: String)
}
