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
    /** A soft sound as a message goes, and another as one arrives in the open chat. */
    val sounds: Boolean = true,
    /** Accented and special letters are sent as plain ones, so more fit in one text. */
    val simpleCharacters: Boolean = false,
    /** Links show a preview (title and picture), fetched from the linked site. Off by default: it visits the site. */
    val linkPreviews: Boolean = false,
    /** How large the chat's text is, as a multiple of the normal size; pinching the chat changes it. */
    val textScale: Float = 1f,
) {
    companion object {
        val SEND_DELAYS = listOf(0, 3, 5, 10)
        val CODE_LIFETIMES = listOf(0, 24, 7 * 24)
        val OFFER_LIFETIMES = listOf(0, 30, 90)
        val TEXT_SCALES = 0.8f..1.8f
    }
}
