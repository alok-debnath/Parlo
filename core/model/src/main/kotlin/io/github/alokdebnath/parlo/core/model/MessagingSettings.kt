package io.github.alokdebnath.parlo.core.model

/** Settings → Messages. */
data class MessagingSettings(
    /** Ask the network to report when each SMS reaches the phone it was sent to. */
    val deliveryReports: Boolean = false,
    /** A message to several people goes as one group MMS that everyone can reply to, not as separate texts. */
    val groupAsMms: Boolean = true,
    /** Picture and other MMS messages download as soon as they are announced. */
    val autoDownloadMms: Boolean = true,
    /** Seconds a message waits after Send, while it can still be taken back; 0 sends at once. */
    val sendDelaySeconds: Int = 0,
    /** A one-time code's notification offers a Copy button. */
    val copyCodes: Boolean = true,
    /** One-time codes are deleted this many hours after they arrive; 0 keeps them. */
    val deleteCodesAfterHours: Int = 0,
    /** Offers are deleted this many days after they arrive; 0 keeps them. */
    val deleteOffersAfterDays: Int = 0,
) {
    companion object {
        val SEND_DELAYS = listOf(0, 3, 5, 10)
        val CODE_LIFETIMES = listOf(0, 24, 7 * 24)
        val OFFER_LIFETIMES = listOf(0, 30, 90)
    }
}
