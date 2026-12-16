package io.github.alokdebnath.parlo.core.messaging

import io.github.alokdebnath.parlo.core.model.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnreadCountsTest {
    @Test
    fun threadFlagsGiveWayToExactCountsWithoutChangingOrder() {
        val pending = Conversation(1, listOf("123"), "hello", 0, null, false, false)
        val read = pending.copy(threadId = 2, unreadCount = 0)
        assertTrue(pending.unread)
        assertFalse(read.unread)
        val rows = listOf(pending, read, pending.copy(threadId = 3))
        val counted = rows.withUnreadCounts(mapOf(1L to 7, 2L to 2))
        assertEquals(listOf(1L, 2L, 3L), counted.map { it.threadId })
        assertEquals(listOf(7, 2, 0), counted.map { it.unreadCount })
        assertFalse(counted.last().unread)
    }
}
