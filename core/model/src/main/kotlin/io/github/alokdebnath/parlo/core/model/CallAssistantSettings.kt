package io.github.alokdebnath.parlo.core.model

/** Settings for the call assistant: Parlo answers a call the user did not, and takes a message. */
data class CallAssistantSettings(
    val enabled: Boolean = false,
    /** How long an incoming call rings before the assistant picks up. */
    val ringSeconds: Int = DEFAULT_RING_SECONDS,
    /** The longest message taken; the call ends after this. */
    val maxMessageSeconds: Int = DEFAULT_MAX_MESSAGE_SECONDS,
    /** When true, calls from numbers saved as contacts keep ringing and are never answered. */
    val skipContacts: Boolean = true,
    val greeting: GreetingChoice = GreetingChoice.Spoken,
    /** The text read aloud for [GreetingChoice.Spoken]; blank means the built-in text. */
    val greetingText: String = "",
    /** The recorded greeting for [GreetingChoice.RecordedFile]: a 16-bit PCM WAV file. */
    val greetingFilePath: String = "",
    val uplinkRoute: UplinkRoute = UplinkRoute.Auto,
) {
    companion object {
        const val DEFAULT_RING_SECONDS = 20
        const val DEFAULT_MAX_MESSAGE_SECONDS = 60
        const val MIN_RING_SECONDS = 5
        const val MAX_RING_SECONDS = 40
        const val MIN_MESSAGE_SECONDS = 10
        const val MAX_MESSAGE_SECONDS = 180
    }
}

/** What the caller hears before the beep. */
enum class GreetingChoice {
    /** Only the beep. */
    ToneOnly,

    /** Text generated with Android's text-to-speech. */
    Spoken,

    /** A WAV file the user recorded. */
    RecordedFile,
}

/**
 * How the greeting reaches the caller. Phones differ: some mix "in-call music" into the call's
 * uplink, others only honour the call-screening track, so the user can pick when Auto is silent.
 */
enum class UplinkRoute { Auto, InCallMusic, CallScreening }
