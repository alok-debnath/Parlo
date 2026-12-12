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
