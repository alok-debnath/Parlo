package io.github.alokdebnath.parlo.feature.messages

import io.github.alokdebnath.parlo.core.model.DeliveryState
import io.github.alokdebnath.parlo.core.model.Message
import io.github.alokdebnath.parlo.core.model.MessageBox
import io.github.alokdebnath.parlo.core.model.MessageKey
import io.github.alokdebnath.parlo.core.model.MessageKind
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatRowsTest {
    private val day = LocalDate.of(2026, 12, 15)
    private val noon = day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private var nextId = 1L

    private fun message(at: Long, incoming: Boolean, from: String = "+919876543210") = Message(
        key = MessageKey(MessageKind.Sms, nextId++),
        threadId = 1,
        box = if (incoming) MessageBox.Inbox else MessageBox.Sent,
        address = from,
        body = "hi",
        dateMillis = at,
        sentAtMillis = null,
        isRead = true,
        delivery = DeliveryState.None,
        subscriptionId = null,
    )

    private fun List<ChatRow>.bubbles() = filterIsInstance<ChatRow.Bubble>()

    @Test
    fun `a heading starts each day, and an hour's quiet gets one too`() {
        val rows = chatRows(
            listOf(message(noon, true), message(noon + 2 * 3_600_000, true), message(noon + 86_400_000, true)),
        )
        assertEquals(ChatRow.Stamp(noon, newDay = true), rows[0])
        assertEquals(ChatRow.Stamp(noon + 2 * 3_600_000, newDay = false), rows[2])
        assertEquals(ChatRow.Stamp(noon + 86_400_000, newDay = true), rows[4])
    }

    @Test
    fun `exactly an hour apart gets no heading of its own`() {
        val rows = chatRows(listOf(message(noon, true), message(noon + STAMP_GAP_MILLIS, true)))
        assertEquals(1, rows.count { it is ChatRow.Stamp })
    }

    @Test
    fun `messages from one side within minutes run together`() {
        val rows = chatRows(
            listOf(message(noon, true), message(noon + 60_000, true), message(noon + 120_000, false)),
        ).bubbles()
        assertTrue(rows[0].firstInGroup)
        assertFalse(rows[0].lastInGroup)
        assertFalse(rows[1].firstInGroup)
        assertTrue(rows[1].lastInGroup)
        assertTrue(rows[2].firstInGroup && rows[2].lastInGroup)
    }

    @Test
    fun `a long pause starts a new run`() {
        val rows = chatRows(listOf(message(noon, false), message(noon + GROUP_GAP_MILLIS, false))).bubbles()
        assertTrue(rows[0].lastInGroup)
        assertTrue(rows[1].firstInGroup)
    }

    @Test
    fun `in a group, another sender starts a new run`() {
        val rows = chatRows(
            listOf(message(noon, true, "+919876543210"), message(noon + 1_000, true, "+918888888888")),
        ).bubbles()
        assertTrue(rows[1].firstInGroup)
    }

    @Test
    fun `the same number written two ways is one sender`() {
        assertTrue(samePerson("+91 98765 43210", "09876543210"))
        assertTrue(samePerson("AX-HDFCBK", "ax-hdfcbk"))
        assertFalse(samePerson("AX-HDFCBK", "VM-HDFCBK"))
    }
}

class ChatReactionsTest {
    private var nextId = 100L
    private fun message(body: String, incoming: Boolean, at: Long) = Message(
        key = MessageKey(MessageKind.Sms, nextId++),
        threadId = 1,
        box = if (incoming) MessageBox.Inbox else MessageBox.Sent,
        address = "+15551234567",
        body = body,
        dateMillis = at,
        sentAtMillis = null,
        isRead = true,
        delivery = DeliveryState.None,
        subscriptionId = null,
    )

    @Test
    fun `an iPhone reaction lands on the message it quotes`() {
        val mine = message("Dinner at 8?", incoming = false, at = 1_000)
        val like = message("Liked “Dinner at 8?”", incoming = true, at = 2_000)
        val bubbles = chatRows(listOf(mine, like)).filterIsInstance<ChatRow.Bubble>()
        assertEquals(1, bubbles.size)
        assertEquals(listOf("👍"), bubbles.single().reactions)
    }

    @Test
    fun `a removed reaction takes it back, and one without its message stays a message`() {
        val mine = message("Dinner at 8?", incoming = false, at = 1_000)
        val like = message("Liked “Dinner at 8?”", incoming = true, at = 2_000)
        val unlike = message("Removed a like from “Dinner at 8?”", incoming = true, at = 3_000)
        val orphan = message("Loved “something older”", incoming = true, at = 4_000)
        val bubbles = chatRows(listOf(mine, like, unlike, orphan)).filterIsInstance<ChatRow.Bubble>()
        assertEquals(emptyList<String>(), bubbles.first().reactions)
        assertEquals(orphan.key, bubbles.last().message.key)
    }
}
