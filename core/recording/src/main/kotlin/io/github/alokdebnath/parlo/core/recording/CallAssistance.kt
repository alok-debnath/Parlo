package io.github.alokdebnath.parlo.core.recording

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Where the call assistant is with a call it picked up. */
enum class AssistancePhase {
    /** Answering the call and getting the greeting ready. */
    Answering,

    /** Playing the greeting to the caller. */
    Greeting,

    /** Recording what the caller says. */
    Recording,

    /** The call has ended and the message is being saved. */
    Saving,
}

/**
 * The call the assistant is handling right now. The phone is silent while it takes the message;
 * [listening] is true when the user chose to hear the caller live.
 */
data class ActiveAssistance(
    val callId: String,
    val phase: AssistancePhase,
    val startedAtMillis: Long,
    val listening: Boolean = false,
)

/**
 * How the last call the assistant answered ended. [messageId] is the saved voice message, or null
 * when the caller left none (so the UI can say "answered a call, no message"). [problem] says why
 * none was saved when the assistant failed.
 */
data class AssistanceResult(
    val callId: String,
    val number: String,
    val messageId: Long?,
    val problem: AssistantProblem? = null,
)

/**
 * The call assistant as the rest of the app sees it: it answers a call the user did not, plays a
 * greeting, records the caller's message and ends the call. Finished messages are in
 * `VoiceMessagesRepository`.
 *
 * Like [CallRecording], the full build binds the real thing (`core:recorder`) and the Play build
 * binds one that reports it as unsupported.
 */
interface CallAssistance {
    /** False in builds without the recorder; the UI then hides the assistant. */
    val isSupported: Boolean

    /** Whether the user has turned the assistant on. */
    val enabled: Flow<Boolean>

    /**
     * True while the user has switched the carrier's no-answer forwarding off through Parlo. Then,
     * with the recorder stopped, a caller nobody answers cannot leave a message anywhere.
     */
    val carrierBackupOff: Flow<Boolean>

    /** The call being handled, or null. The call screen should show it as the assistant's, not the user's. */
    val active: StateFlow<ActiveAssistance?>

    /** Why the last message could not be taken; null once one succeeds. */
    val lastError: StateFlow<AssistantProblem?>

    /** Set when the assistant finishes with a call it answered; null before the first one. */
    val lastResult: StateFlow<AssistanceResult?>

    /** Starts following calls in [scope]; the InCallService calls this. */
    fun attach(scope: CoroutineScope)

    /** The "send to assistant" action: answers the ringing call [callId] now and takes a message. */
    fun sendToAssistant(callId: String)

    /**
     * The user takes the call back from the assistant: the session stops, nothing is saved, the
     * microphone is unmuted and the call stays up.
     */
    fun takeOver(callId: String)

    /**
     * While the assistant has [callId], the phone plays nothing of the caller: the call is on the
     * earpiece at its lowest volume. With [on] the caller is played live (headset if connected,
     * else speaker) at the user's own volume; off goes back to silent. Ignored for other calls.
     */
    fun setListening(callId: String, on: Boolean)
}

/** Why the call assistant could not take a message. */
enum class AssistantProblem {
    RecorderNotRunning,
    CouldNotStart,

    /** The phone cannot play the greeting into a call. */
    NoPlayRoute,
    MuteFailed,
    LostContact,
    GreetingFailed,
    AudioUnavailable,
    RecordingStopped,
    CouldNotCopy,
    CouldNotSave,

    /** Anything else; the log has the detail. */
    Failed,
}
