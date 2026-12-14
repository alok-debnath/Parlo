package io.github.alokdebnath.parlo.core.model

/** Settings → Record calls. */
data class RecordingSettings(
    val autoRecord: AutoRecord = AutoRecord.Off,
    /** Numbers recorded automatically when [autoRecord] is [AutoRecord.SelectedNumbers]. */
    val selectedNumbers: Set<String> = emptySet(),
    val mode: RecorderMode = RecorderMode.KeepRunning,
    /**
     * Whether Parlo may briefly switch wireless debugging on, on Wi-Fi, to start the recorder after
     * a restart. Null until the user decides: on for the wireless debugging way, off for a computer's.
     */
    val restartByItself: Boolean? = null,
)

/** Which calls are recorded without pressing Record. */
enum class AutoRecord { Off, AllCalls, UnsavedNumbers, SelectedNumbers }

/**
 * How the recorder stays available. It runs as the shell user and dies with adbd, so either USB
 * debugging stays on, or the recorder is started over wireless debugging for each call.
 */
enum class RecorderMode {
    /** Started once; wireless debugging is then switched off and USB debugging keeps it alive. */
    KeepRunning,

    /** Started at the beginning of each call over wireless debugging, which must stay on. */
    PerCall,
}
