package io.github.alokdebnath.parlo.feature.messages

import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.messaging.BlockRule
import io.github.alokdebnath.parlo.core.messaging.insight.MessageCategory
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.Conversation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationRowsTest {
    private val lookup = CompletableDeferred<Unit>()
    private val requested = mutableListOf<String>()
    private var name: String? = "Ada"
    private val callers = object : CallerInfoRepository {
        override val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override fun invalidate() {
            changes.tryEmit(Unit)
        }
        override fun cached(number: String): CallerInfo? = null
        override suspend fun lookup(number: String): CallerInfo {
            requested += number
            lookup.await()
            return CallerInfo(number, name?.let { 1L }, name, null, null)
        }
    }
    private val chat = Conversation(1, listOf("5551234"), "hello", 0, null, false, false)
    private val business = chat.copy(threadId = 2, addresses = listOf("AX-HDFCBK-S"), snippet = "Your OTP is 4821")
    private val blocked = listOf(BlockRule(1, BlockRule.Kind.Keyword, "hello"))

    @Test
    fun firstFrameNeedsNoLookupsAndRespectsBlockRulesAndArchive() = runTest {
        val archived = business.copy(threadId = 3, archived = true)
        val source = flowOf(listOf(chat, business, archived))
        val first = previews(source, flowOf(blocked), callers).filterNotNull().first().rows.inbox()
        assertFalse(first.loading)
        assertEquals(listOf(2L), first.shown.map { it.key })
        assertEquals(1, first.archivedCount)
        assertEquals(1, first.unreadConversations)
        assertNull(first.shown.single().category)
        assertTrue(requested.isEmpty())
    }

    @Test
    fun slowContactsDoNotHoldUpInboxAndNamesSurviveCountUpdates() = runTest {
        val source = MutableStateFlow(listOf(chat, business))
        val states = mutableListOf<List<ConversationItem>>()
        conversationRows(previews(source, flowOf(blocked), callers), callers)
            .filterNotNull().onEach { states += it }.launchIn(backgroundScope)
        runCurrent()
        assertEquals(2, states.first().size)
        assertTrue(states.first().first().blocked)
        lookup.complete(Unit)
        runCurrent()
        assertEquals("Ada", states.last().first().title)
        assertFalse(states.last().first().blocked)
        assertEquals(MessageCategory.OneTimeCode, states.last().last().category)
        source.value = listOf(chat.copy(unreadCount = 5), business)
        runCurrent()
        assertEquals(5, states.last().first().conversation.unreadCount)
        assertEquals("Ada", states.last().first().title)
        assertEquals(listOf("5551234"), requested)
        name = null
        callers.invalidate()
        runCurrent()
        assertTrue(states.last().first().blocked)
        assertEquals(2, requested.size)
    }

    @Test
    fun aRemovedThreadCannotReturnWhenItsLookupFinishes() = runTest {
        val source = MutableStateFlow(listOf(chat))
        val states = mutableListOf<List<ConversationItem>>()
        conversationRows(previews(source, flowOf(emptyList()), callers), callers)
            .filterNotNull().onEach { states += it }.launchIn(backgroundScope)
        runCurrent()
        source.value = emptyList()
        runCurrent()
        lookup.complete(Unit)
        runCurrent()
        assertTrue(states.last().isEmpty())
    }

    @Test
    fun permissionChangesRefreshUnknownNamesAndDeniedIsNotAnEmptyInbox() = runTest {
        val permissions = MutableStateFlow(0)
        val source = MutableStateFlow<List<Conversation>?>(null)
        val states = mutableListOf<List<ConversationItem>?>()
        name = null
        lookup.complete(Unit)
        conversationRows(previews(source, flowOf(blocked), callers, permissions), callers)
            .onEach { states += it }.launchIn(backgroundScope)
        runCurrent()
        assertNull(states.single())
        source.value = listOf(chat)
        runCurrent()
        assertTrue(states.last()!!.single().blocked)
        name = "Ada"
        permissions.value++
        runCurrent()
        assertFalse(states.last()!!.single().blocked)
        source.value = null
        runCurrent()
        assertNull(states.last())
        source.value = emptyList()
        runCurrent()
        assertEquals(emptyList<ConversationItem>(), states.last())
    }

    @Test
    fun olderNumberCannotDelayCategoriesForRecentBusinessSenders() = runTest {
        val source = flowOf(List(20) { business.copy(threadId = 10L + it) } + chat)
        val states = mutableListOf<List<ConversationItem>>()
        conversationRows(previews(source, flowOf(emptyList()), callers), callers)
            .filterNotNull().onEach { states += it }.launchIn(backgroundScope)
        runCurrent()
        assertEquals(MessageCategory.OneTimeCode, states.last().first().category)
        assertFalse(lookup.isCompleted)
    }
}
