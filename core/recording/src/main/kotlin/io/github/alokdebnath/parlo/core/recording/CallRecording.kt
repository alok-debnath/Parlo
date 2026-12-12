package io.github.alokdebnath.parlo.core.recording

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/** The call being recorded right now. */
data class ActiveRecording(val callId: String, val startedAtMillis: Long)

/**
 * Call recording as the rest of the app sees it.
 *
 * The full build binds the recorder (`core:recorder`), which runs as the shell user through
 * wireless debugging. The Play build leaves that code out entirely and binds an implementation
 * that reports recording as unsupported, so nothing it ships touches ADB.
 */
interface CallRecording {
    /** False in builds without the recorder; the UI then hides recording. */
    val isSupported: Boolean

    val active: StateFlow<ActiveRecording?>

    /** Why the last recording could not start or be saved; null once one succeeds. */
    val lastError: StateFlow<String?>

    /** Starts following calls in [scope]; the InCallService calls this. */
    fun attach(scope: CoroutineScope)

    /** The Record button: starts or stops recording [callId]. */
    fun toggle(callId: String)
}
