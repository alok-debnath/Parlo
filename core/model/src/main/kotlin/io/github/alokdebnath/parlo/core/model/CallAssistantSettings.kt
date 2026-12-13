package io.github.alokdebnath.parlo.core.model

/** Settings for the call assistant: Parlo answers a call the user did not, and takes a message. */
data class CallAssistantSettings(
    val enabled: Boolean = false,
    /** How long an incoming call rings before the assistant picks up. */
    val ringSeconds: Int = DEFAULT_RING_SECONDS,
    /** The longest message taken; the call ends after this. */
    val maxMessageSeconds: Int = DEFAULT_MAX_MESSAGE_SECONDS,
    /** When true, calls from numbers saved as contacts keep ringing and are never answered. */
    val skipContacts: Boolean = false,
    /** What callers hear; also what contacts hear when [separateUnknownGreeting] is off. */
    val greeting: Greeting = Greeting(),
    /** When true, callers who are not in the contacts hear [unknownGreeting] instead. */
    val separateUnknownGreeting: Boolean = false,
    val unknownGreeting: Greeting = Greeting(),
    val uplinkRoute: UplinkRoute = UplinkRoute.Auto,
) {
    /** The greeting for a caller who is, or is not, in the contacts. */
    fun greetingFor(callerIsContact: Boolean): Greeting =
        if (separateUnknownGreeting && !callerIsContact) unknownGreeting else greeting

    fun greeting(slot: GreetingSlot): Greeting = when (slot) {
        GreetingSlot.Standard -> greeting
        GreetingSlot.Unknown -> unknownGreeting
    }

    /** A copy with the greeting in [slot] replaced by what [transform] makes of it. */
    fun withGreeting(slot: GreetingSlot, transform: (Greeting) -> Greeting): CallAssistantSettings = when (slot) {
        GreetingSlot.Standard -> copy(greeting = transform(greeting))
        GreetingSlot.Unknown -> copy(unknownGreeting = transform(unknownGreeting))
    }

    companion object {
        const val DEFAULT_RING_SECONDS = 20
        const val DEFAULT_MAX_MESSAGE_SECONDS = 60
        const val MIN_RING_SECONDS = 5
        const val MAX_RING_SECONDS = 40
        const val MIN_MESSAGE_SECONDS = 10
        const val MAX_MESSAGE_SECONDS = 180
    }
}

/** One greeting: what is played to the caller before the beep. */
data class Greeting(
    val kind: GreetingChoice = GreetingChoice.Spoken,
    /** The text read aloud for [GreetingChoice.Spoken]; blank means the built-in text. */
    val text: String = "",
    /** The language tag of the voice that reads [text]; blank follows the phone's language. */
    val languageTag: String = "",
    /** The recorded greeting for [GreetingChoice.RecordedFile]: a 16-bit PCM WAV file. */
    val filePath: String = "",
)

/** Which of the two greetings is meant. */
enum class GreetingSlot { Standard, Unknown }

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
