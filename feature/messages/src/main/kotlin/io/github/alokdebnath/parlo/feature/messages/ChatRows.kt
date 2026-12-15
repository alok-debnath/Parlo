package io.github.alokdebnath.parlo.feature.messages

import io.github.alokdebnath.parlo.core.messaging.insight.Tapback
import io.github.alokdebnath.parlo.core.messaging.insight.TapbackAction
import io.github.alokdebnath.parlo.core.messaging.insight.parseTapback
import io.github.alokdebnath.parlo.core.model.Message
import io.github.alokdebnath.parlo.core.model.MessageKey
import io.github.alokdebnath.parlo.core.model.samePhoneNumber
import java.time.LocalDate

/** What a chat shows, top to bottom: a time heading, then the messages after it. */
internal sealed interface ChatRow {
    /** A heading with the time: at each new day ([newDay]), and after an hour's quiet within one. */
    data class Stamp(val millis: Long, val newDay: Boolean) : ChatRow

    /**
     * A message, with where it sits in its run of messages from the same side: a run's bubbles
     * sit close together and only its last one shows the time.
     */
    data class Bubble(
        val message: Message,
        val firstInGroup: Boolean,
        val lastInGroup: Boolean,
        /** Reactions sent as texts by iPhones ("Liked “…”"), shown on this message instead of as messages. */
        val reactions: List<String> = emptyList(),
    ) : ChatRow
}

/**
 * Lays out [messages] (oldest first) as a chat: a heading wherever the day changes, and
 * messages from the same sender within [GROUP_GAP_MILLIS] of each other run together.
 */
internal fun chatRows(messages: List<Message>, tapback: (String) -> Tapback? = ::parseTapback): List<ChatRow> {
    val (shown, reactions) = foldReactions(messages, tapback)
    return layOut(shown, reactions)
}

/**
 * Takes reaction texts out of [messages] and gives each to the message it quotes: the latest
 * earlier one whose text starts with the quote. A removed reaction takes back the same emoji. A
 * reaction whose message isn't loaded stays as a message.
 */
private fun foldReactions(
    messages: List<Message>,
    tapback: (String) -> Tapback?,
): Pair<List<Message>, Map<MessageKey, List<String>>> {
    val reactions = HashMap<MessageKey, MutableList<String>>()
    val shown = ArrayList<Message>(messages.size)
    messages.forEachIndexed { index, message ->
        val reaction = message.body.takeIf { it.isNotEmpty() && message.attachments.isEmpty() }?.let(tapback)
        val quoted = reaction?.quoted?.trimEnd('…', '.')?.trim()
        val target = if (reaction == null || quoted.isNullOrEmpty()) {
            null
        } else {
            (index - 1 downTo 0).map { messages[it] }.firstOrNull { it.body.trim().startsWith(quoted) }
        }
        if (reaction == null || target == null) {
            shown += message
            return@forEachIndexed
        }
        val list = reactions.getOrPut(target.key) { mutableListOf() }
        if (reaction.action == TapbackAction.Removed) list.remove(reaction.emoji) else list += reaction.emoji
    }
    return shown to reactions
}

private fun layOut(messages: List<Message>, reactions: Map<MessageKey, List<String>>): List<ChatRow> {
    val rows = ArrayList<ChatRow>(messages.size + 8)
    var lastDay: LocalDate? = null
    messages.forEachIndexed { index, message ->
        val day = message.dateMillis.toLocalDate()
        val previousAt = messages.getOrNull(index - 1)?.dateMillis
        if (day != lastDay || (previousAt != null && message.dateMillis - previousAt > STAMP_GAP_MILLIS)) {
            rows += ChatRow.Stamp(message.dateMillis, newDay = day != lastDay)
            lastDay = day
        }
        val previous = messages.getOrNull(index - 1)
        val next = messages.getOrNull(index + 1)
        rows += ChatRow.Bubble(
            message = message,
            firstInGroup = previous == null || !sameRun(previous, message),
            lastInGroup = next == null || !sameRun(message, next),
            reactions = reactions[message.key].orEmpty(),
        )
    }
    return rows
}

private fun sameRun(earlier: Message, later: Message): Boolean = earlier.isIncoming == later.isIncoming &&
    (!earlier.isIncoming || samePerson(earlier.address, later.address)) &&
    later.dateMillis - earlier.dateMillis < GROUP_GAP_MILLIS &&
    earlier.dateMillis.toLocalDate() == later.dateMillis.toLocalDate()

/** Whether two senders are the same: phone numbers by their last digits, names by text. */
internal fun samePerson(a: String, b: String): Boolean = a.equals(b, ignoreCase = true) || samePhoneNumber(a, b)

/** A quiet spell this long gets a time heading, as in iMessage. */
internal const val STAMP_GAP_MILLIS = 60 * 60 * 1000L

/** Messages further apart than this start a new run. */
internal const val GROUP_GAP_MILLIS = 3 * 60 * 1000L
