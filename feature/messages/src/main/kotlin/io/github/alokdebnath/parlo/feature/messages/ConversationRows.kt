package io.github.alokdebnath.parlo.feature.messages

import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.util.PermissionsChanged
import io.github.alokdebnath.parlo.core.messaging.BlockRule
import io.github.alokdebnath.parlo.core.messaging.BlockRules
import io.github.alokdebnath.parlo.core.messaging.MessagesRepository
import io.github.alokdebnath.parlo.core.messaging.insight.MessageCategory
import io.github.alokdebnath.parlo.core.messaging.insight.categorize
import io.github.alokdebnath.parlo.core.messaging.insight.spamVerdict
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.Conversation
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.yield

/** The tab badge keeps the first inbox frame ready, without starting contact queries or spam checks. */
@Singleton
class MessageInbox @Inject constructor(
    messages: MessagesRepository,
    rules: BlockRules,
    permissions: PermissionsChanged,
    callers: CallerInfoRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    private class Preview(val snapshot: ConversationSnapshot) {
        val state = snapshot.rows.inbox()
        val unread = state.items.count { it.unread && !it.conversation.muted }
    }

    private val preview = previews(messages.observeConversations(), rules.observe(), callers, permissions.changes)
        .map { it?.let(::Preview) }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000, 0), null)

    val unread = preview.map { it?.unread ?: 0 }
    internal val rows = conversationRows(preview.map { it?.snapshot }, callers)
        .flowOn(Dispatchers.Default)
        .shareIn(scope, SharingStarted.WhileSubscribed(5_000, 0), replay = 1)

    internal val current get() = preview.value?.state
}

internal fun List<ConversationItem>.inbox(): ConversationsUiState {
    val active = filterNot { it.conversation.archived }
    return ConversationsUiState(
        loading = false,
        canRead = true,
        items = active,
        shown = active.filterNot { it.blocked },
        archivedCount = size - active.size,
    )
}

internal class ConversationSnapshot(val rows: List<ConversationItem>, val contactsVersion: Any)

internal fun previews(
    source: Flow<List<Conversation>?>,
    rules: Flow<List<BlockRule>>,
    callers: CallerInfoRepository,
    permissionChanges: Flow<Int> = flowOf(0),
): Flow<ConversationSnapshot?> = combine(
    source,
    rules,
    combine(callers.changes.onStart { emit(Unit) }, permissionChanges) { _, _ -> Any() },
) { chats, rules, version ->
    if (chats == null) return@combine null
    val rows = chats.map { chat ->
        val people = chat.addresses.map { callers.cached(it) ?: CallerInfo.unknown(it) }
        val address = chat.addresses.singleOrNull().orEmpty()
        val known = people.any { it.contactId != null }
        ConversationItem(
            chat,
            people,
            category = if (known || chat.isGroup) MessageCategory.Personal else null,
            blocked = !known && rules.any { it.matches(address, chat.snippet) },
        )
    }
    ConversationSnapshot(rows, version)
}

private class Insight(val address: String, val body: String, val category: MessageCategory, val spam: Boolean)

/** Reuse classifications across count, draft and pin changes. Only the latest snippet per thread is retained. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun conversationRows(
    source: Flow<ConversationSnapshot?>,
    callers: CallerInfoRepository,
): Flow<List<ConversationItem>?> = flow<List<ConversationItem>?> {
    var contactsVersion: Any? = null
    val people = mutableMapOf<String, CallerInfo>()
    val insights = mutableMapOf<Long, Insight>()
    val updates = source.transformLatest { snapshot ->
        if (snapshot == null) {
            insights.clear()
            people.clear()
            emit(null)
            return@transformLatest
        }
        if (snapshot.contactsVersion !== contactsVersion) {
            people.clear()
            contactsVersion = snapshot.contactsVersion
        }
        val rows = snapshot.rows
        val cold = people.isEmpty() && insights.isEmpty()
        if (cold) {
            emit(rows)
            yield()
        }
        val addresses = rows.flatMapTo(linkedSetOf()) { it.conversation.addresses }
        people.keys.retainAll(addresses)
        insights.keys.retainAll(rows.mapTo(hashSetOf()) { it.key })
        val missing = mutableListOf<String>()
        for (address in addresses) {
            if (address in people || address.none(Char::isDigit) || address.any(Char::isLetter)) continue
            val cached = callers.cached(address)
            if (cached == null) missing += address else people[address] = cached
        }

        fun enrich(item: ConversationItem, classify: Boolean): ConversationItem {
            val chat = item.conversation
            val senders = item.people.map { people[it.number] ?: it }
            if (senders.any { it.contactId != null }) {
                return ConversationItem(chat, senders)
            }
            if (chat.isGroup) return item
            val address = chat.addresses.singleOrNull().orEmpty()
            val body = chat.snippet
            var insight = insights[item.key]?.takeIf { it.address == address && it.body == body }
            if (insight == null && classify) {
                insight =
                    Insight(
                        address,
                        body,
                        categorize(address, body, false),
                        spamVerdict(address, body, false).likelySpam,
                    )
                insights[item.key] = insight
            }
            if (insight == null) return item
            return item.copy(category = insight.category, likelySpam = insight.spam && !chat.notSpam)
        }

        val initial = if (people.isEmpty() && insights.isEmpty()) rows else rows.map { enrich(it, false) }
        if (!cold || initial !== rows) emit(initial)
        if (missing.isEmpty() && initial.none { it.category == null }) return@transformLatest
        yield()

        suspend fun resolve(numbers: List<String>) {
            for (batch in numbers.chunked(PARALLEL_LOOKUPS)) {
                val results = coroutineScope { batch.map { async { callers.lookup(it) } }.awaitAll() }
                results.forEach { people[it.number] = it }
            }
        }

        // Publish recent names and warnings before processing the rest of a large inbox.
        val recent = rows.take(FIRST_ROWS).flatMapTo(hashSetOf()) { it.conversation.addresses }
        val (priority, remaining) = missing.partition { it in recent }
        resolve(priority.take(FIRST_ROWS))
        val updated = initial.toMutableList()
        for (index in 0 until minOf(rows.size, FIRST_ROWS)) {
            updated[index] = enrich(rows[index], true)
        }
        if (rows.size > FIRST_ROWS) emit(updated.toList())
        for (index in FIRST_ROWS until rows.size) {
            currentCoroutineContext().ensureActive()
            updated[index] = enrich(rows[index], true)
        }
        emit(updated)
        val rest = priority.drop(FIRST_ROWS) + remaining
        if (rest.isNotEmpty()) {
            resolve(rest)
            emit(rows.map { enrich(it, true) })
        }
    }
    emitAll(updates)
}.distinctUntilChanged()

private const val PARALLEL_LOOKUPS = 8
private const val FIRST_ROWS = 16
