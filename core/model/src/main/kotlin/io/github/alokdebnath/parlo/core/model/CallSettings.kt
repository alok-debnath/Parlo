package io.github.alokdebnath.parlo.core.model

/** The call settings the user controls, grouped as One UI groups them. */
data class CallSettings(
    val quickDeclineMessages: List<String> = DEFAULT_QUICK_DECLINE_MESSAGES,
    // Answering and ending calls
    val volumeUpAnswers: Boolean = false,
    val autoAnswerOnHeadset: Boolean = false,
    val autoAnswerDelaySeconds: Int = 5,
    // Call alerts
    val vibrateOnAnswer: Boolean = false,
    val vibrateOnEnd: Boolean = false,
    val endTone: Boolean = false,
    // During calls
    val proximityScreenOff: Boolean = true,
    /** Keep what was typed on the keypad during a call, with the call in Recents. */
    val keepTypedDigits: Boolean = true,
    // Block numbers
    val blockUnknown: Boolean = false,
    val blockHidden: Boolean = false,
    // Call display
    val callDisplay: CallDisplay = CallDisplay.PopUp,
    val callStyle: CallStyle = CallStyle.Poster,
) {
    companion object {
        val DEFAULT_QUICK_DECLINE_MESSAGES = listOf(
            "Sorry, I'm busy. Call back later.",
            "I'm in a meeting.",
            "I'll call you back.",
            "Can't talk now. Text me.",
        )
    }
}

/**
 * How an incoming call shows while the phone is unlocked and in use: the full call screen, or
 * Android's pop-up call notification. A locked phone always shows it full screen.
 */
enum class CallDisplay { FullScreen, PopUp }

/**
 * How the call screens are laid out, in the order the picker shows them. [Poster], the default,
 * fills the screen with the caller's photo under frosted glass buttons and a soft blur; [OneUi]
 * centres the caller and answers with two circles dragged outwards; [Classic] is the old OnePlus
 * look: the name large on the left and a single button swiped up to answer or down to decline.
 * Stored by name, so the order can change freely.
 */
enum class CallStyle { Poster, OneUi, Classic }
