package io.github.alokdebnath.parlo.feature.messages

import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationSearchTest {
    private fun item(id: Long, number: String, name: String?, snippet: String) = ConversationItem(
        Conversation(id, listOf(number), snippet, 0, 0, hasError = false, hasAttachment = false),
        listOf(CallerInfo(number, null, name, null, null)),
    )

    private val items = listOf(
        item(1, "+919876543210", "Priya Sharma", "See you at 5"),
        item(2, "AX-HDFCBK-S", null, "Rs 500 debited from A/c XX1234"),
        item(3, "+918888888888", null, "Your OTP is 4821"),
    )

    @Test
    fun `finds by name, with a typo`() {
        assertEquals(listOf(1L), items.search("priya sharam").map { it.key })
    }

    @Test
    fun `finds by number digits and by sender name`() {
        assertEquals(listOf(3L), items.search("88888").map { it.key })
        assertEquals(listOf(2L), items.search("hdfcbk").map { it.key })
    }

    @Test
    fun `finds by the last message`() {
        assertEquals(listOf(2L), items.search("debited").map { it.key })
    }

    @Test
    fun `a blank query keeps everything`() {
        assertEquals(items, items.search("  "))
    }

    @Test
    fun `only phone numbers are dialable`() {
        assertTrue(isDialable("+91 98765 43210"))
        assertTrue(isDialable("121"))
        assertFalse(isDialable("AX-HDFCBK"))
        assertFalse(isDialable("12"))
    }
}
