@file:Suppress("ktlint:standard:max-line-length")

package io.github.alokdebnath.parlo.core.messaging.insight

/** Whether a reaction was put on a message or taken off. */
enum class TapbackAction { Added, Removed }

/**
 * An iPhone reaction that reached an Android phone as plain text.
 *
 * [quoted] is the text of the message reacted to, without quotes or a closing `…`; it is null when
 * the reaction was to an attachment ("Liked an image"). [truncated] says the text was cut with `…`,
 * so match it with `startsWith`.
 */
data class Tapback(val emoji: String, val action: TapbackAction, val quoted: String?, val truncated: Boolean)

private val HEART = "❤️"
private val EMPHASIS = "‼️"

private val ADDED = mapOf(
    "loved" to HEART,
    "liked" to "👍",
    "disliked" to "👎",
    "laughed at" to "😂",
    "emphasized" to EMPHASIS,
    "questioned" to "❓",
)
private val REMOVED = mapOf(
    "heart" to HEART,
    "like" to "👍",
    "dislike" to "👎",
    "laugh" to "😂",
    "exclamation" to EMPHASIS,
    "emphasis" to EMPHASIS,
    "question mark" to "❓",
    "question" to "❓",
)
private const val OPEN = "[“\"]"
private const val CLOSE = "[”\"]"
private const val ATTACHMENT = "an? (?:image|photo|video|movie|attachment|voice message|audio message|sticker|link|location|contact card|file)"

private val ADDED_QUOTE = Regex(
    """^(${ADDED.keys.joinToString("|")}) $OPEN(.*)$CLOSE$""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
)
private val ADDED_ATTACHMENT = Regex("""^(${ADDED.keys.joinToString("|")}) $ATTACHMENT$""", RegexOption.IGNORE_CASE)
private val REMOVED_QUOTE = Regex(
    """^Removed an? (${REMOVED.keys.joinToString("|")}) from $OPEN(.*)$CLOSE$""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
)
private val REMOVED_ATTACHMENT =
    Regex("""^Removed an? (${REMOVED.keys.joinToString("|")}) from $ATTACHMENT$""", RegexOption.IGNORE_CASE)
private val REACTED = Regex("""^Reacted (\S+) to $OPEN(.*)$CLOSE$""", RegexOption.DOT_MATCHES_ALL)
private val REACTED_ATTACHMENT = Regex("""^Reacted (\S+) to $ATTACHMENT$""", RegexOption.IGNORE_CASE)
private val UNREACTED = Regex("""^Removed (\S+) from $OPEN(.*)$CLOSE$""", RegexOption.DOT_MATCHES_ALL)

/**
 * Reads an iPhone tapback sent over SMS, such as `Loved “See you at 8”`, `Removed a like from “…”`
 * or `Reacted 😮 to “…”`. Curly and straight quotes both work. Returns null for any other text.
 */
fun parseTapback(body: String): Tapback? {
    val text = body.trim()
    ADDED_QUOTE.matchEntire(text)?.let {
        return tapback(ADDED.getValue(it.groupValues[1].lowercase()), TapbackAction.Added, it.groupValues[2])
    }
    ADDED_ATTACHMENT.matchEntire(text)?.let {
        return Tapback(ADDED.getValue(it.groupValues[1].lowercase()), TapbackAction.Added, null, false)
    }
    REMOVED_QUOTE.matchEntire(text)?.let {
        return tapback(REMOVED.getValue(it.groupValues[1].lowercase()), TapbackAction.Removed, it.groupValues[2])
    }
    REMOVED_ATTACHMENT.matchEntire(text)?.let {
        return Tapback(REMOVED.getValue(it.groupValues[1].lowercase()), TapbackAction.Removed, null, false)
    }
    REACTED.matchEntire(text)?.takeIf {
        isEmoji(it.groupValues[1])
    }?.let { return tapback(it.groupValues[1], TapbackAction.Added, it.groupValues[2]) }
    REACTED_ATTACHMENT.matchEntire(text)?.takeIf {
        isEmoji(it.groupValues[1])
    }?.let { return Tapback(it.groupValues[1], TapbackAction.Added, null, false) }
    UNREACTED.matchEntire(text)?.takeIf {
        isEmoji(it.groupValues[1])
    }?.let { return tapback(it.groupValues[1], TapbackAction.Removed, it.groupValues[2]) }
    return null
}

private fun isEmoji(s: String) = s.none { it.isLetterOrDigit() }

private fun tapback(emoji: String, action: TapbackAction, quoted: String): Tapback {
    val truncated = quoted.endsWith("…")
    return Tapback(emoji, action, quoted.removeSuffix("…"), truncated)
}
