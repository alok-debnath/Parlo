package io.github.alokdebnath.parlo.feature.messages

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.util.LruCache
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.util.PermissionsChanged
import io.github.alokdebnath.parlo.core.data.util.isGranted
import io.github.alokdebnath.parlo.core.messaging.BlockRule
import io.github.alokdebnath.parlo.core.messaging.BlockRules
import io.github.alokdebnath.parlo.core.messaging.MessageFilter
import io.github.alokdebnath.parlo.core.messaging.MessagesRepository
import io.github.alokdebnath.parlo.core.messaging.SmsRole
import io.github.alokdebnath.parlo.core.messaging.insight.MessageCategory
import io.github.alokdebnath.parlo.core.messaging.insight.categorize
import io.github.alokdebnath.parlo.core.messaging.insight.spamVerdict
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.Conversation
import io.github.alokdebnath.parlo.core.model.MessageHit
import io.github.alokdebnath.parlo.core.model.SearchQuery
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Which conversations a list shows. */
enum class ConversationFolder { Inbox, Archived, Trash }

/** A filter over the inbox, by what the conversation's latest message is. */
enum class ConversationFilter { All, Personal, Codes, Transactions, Updates, Offers, Blocked }

/**
 * A filter the search offers on its own. Unread, Known and Unknown pick conversations (and combine); the
 * rest pick messages, and one of them applies at a time.
 */
enum class SearchFilter(val messageFilter: MessageFilter? = null) {
    Unread,
    Known,
    Unknown,
    Starred(MessageFilter.Starred),
    Images(MessageFilter.Images),
    Videos(MessageFilter.Videos),
    Links(MessageFilter.Links),
    Places(MessageFilter.Places),
}

internal fun ConversationItem.passes(filter: SearchFilter): Boolean = when (filter) {
    SearchFilter.Unread -> unread
    SearchFilter.Known -> people.any { it.contactId != null }
    SearchFilter.Unknown -> people.none { it.contactId != null }
    else -> true
}

/** A conversation as the list shows it: with the names behind its numbers and what kind it is. */
data class ConversationItem(
    val conversation: Conversation,
    val people: List<CallerInfo>,
    val category: MessageCategory = MessageCategory.Personal,
    /** Blocked by one of the user's rules: kept out of the main list. */
    val blocked: Boolean = false,
    /** Reads like a scam: still listed, with a warning, and under Spam and blocked too. */
    val likelySpam: Boolean = false,
) {
    val key: Long get() = conversation.threadId
    val title: String get() = people.joinToString(", ") { it.name ?: displayAddress(it.number) }
    val photoUri: String? get() = people.singleOrNull()?.photoUri
    val unread: Boolean get() = conversation.unreadCount > 0
}

data class ConversationsUiState(
    val folder: ConversationFolder = ConversationFolder.Inbox,
    val loading: Boolean = true,
    val canRead: Boolean = false,
    /** Parlo is the default SMS app: it receives messages and can send them. */
    val isDefault: Boolean = false,
    val items: List<ConversationItem> = emptyList(),
    /** [items] after the filter, or the ones matching [query] while searching. */
    val shown: List<ConversationItem> = emptyList(),
    /** Messages whose text matches [query], from every conversation. */
    val hits: List<MessageHit> = emptyList(),
    val filter: ConversationFilter = ConversationFilter.All,
    /** The filters worth offering: those with at least one conversation. */
    val filters: List<ConversationFilter> = emptyList(),
    val archivedCount: Int = 0,
    val searching: Boolean = false,
    val query: String = "",
    /** The search filters applied, in the order they were tapped. */
    val searchFilters: Set<SearchFilter> = emptySet(),
    val selected: Set<Long> = emptySet(),
) {
    /** What the search lists is narrowed by a query, a filter, or both. */
    val hasSearch: Boolean get() = hasQuery || searchFilters.isNotEmpty()

    /** The filters still on offer: those not applied, the message one only while none is applied. */
    val offeredFilters: List<SearchFilter>
        get() {
            val messageApplied = searchFilters.any { it.messageFilter != null }
            return SearchFilter.entries.filter { it !in searchFilters && !(messageApplied && it.messageFilter != null) }
        }

    val selecting: Boolean get() = selected.isNotEmpty()
    val hasQuery: Boolean get() = query.isNotBlank()
    val unreadConversations: Int get() = items.count { it.unread && !it.blocked }
    val selectedItems: List<ConversationItem> get() = items.filter { it.key in selected }
}

/** The conversations matching [raw]: a person's name (typo tolerant), their number, or the last message's text. */
internal fun List<ConversationItem>.search(raw: String): List<ConversationItem> {
    val query = SearchQuery.parse(raw) ?: return this
    return filter { item ->
        item.people.any { person -> person.name?.let(query::nameMatch) != null } ||
            item.conversation.addresses.any { query.matchesNumber(it) || it.contains(query.text, ignoreCase = true) } ||
            item.title.contains(query.text, ignoreCase = true) ||
            item.conversation.snippet.contains(query.text, ignoreCase = true)
    }
}

internal fun ConversationItem.passes(filter: ConversationFilter): Boolean = when (filter) {
    ConversationFilter.All -> !blocked
    ConversationFilter.Blocked -> blocked || likelySpam
    ConversationFilter.Personal -> !blocked && category == MessageCategory.Personal
    ConversationFilter.Codes -> !blocked && category == MessageCategory.OneTimeCode
    ConversationFilter.Transactions -> !blocked && category == MessageCategory.Transaction
    ConversationFilter.Updates -> !blocked && category == MessageCategory.Update
    ConversationFilter.Offers -> !blocked && category == MessageCategory.Promotion
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel(assistedFactory = ConversationsViewModel.Factory::class)
class ConversationsViewModel @AssistedInject constructor(
    @Assisted private val folder: ConversationFolder,
    private val application: Application,
    private val messages: MessagesRepository,
    private val callers: CallerInfoRepository,
    private val permissions: PermissionsChanged,
    private val callPlacer: CallPlacer,
    blockRules: BlockRules,
) : AndroidViewModel(application) {
    private val access = MutableStateFlow(readAccess())
    private val ui = MutableStateFlow(Ui())

    private data class Ui(
        val searching: Boolean = false,
        val selected: Set<Long> = emptySet(),
        val filter: ConversationFilter = ConversationFilter.All,
        val searchFilters: Set<SearchFilter> = emptySet(),
    )

    private val source = when (folder) {
        ConversationFolder.Trash -> messages.observeTrash()
        else -> messages.observeConversations()
    }

    private val items = combine(
        source,
        blockRules.observe(),
        // Contacts edited elsewhere change the names shown.
        callers.changes.onStart { emit(Unit) },
    ) { conversations, rules, _ -> conversations to rules }
        .transformLatest { (conversations, rules) ->
            // At once with the names already known, so the list shows without waiting on contacts…
            emit(conversations.map { item(it, rules) })
            // …then again once the rest are looked up, several at a time. Business senders such as
            // "AD-HDFCBK-S" can't be contacts, so they are never looked up.
            val missing = conversations.asSequence().flatMap { it.addresses }
                .filter { isPhoneNumber(it) && callers.cached(it) == null }
                .distinct().toList()
            if (missing.isEmpty()) return@transformLatest
            val gate = Semaphore(PARALLEL_LOOKUPS)
            coroutineScope { missing.map { async { gate.withPermit { callers.lookup(it) } } }.awaitAll() }
            emit(conversations.map { item(it, rules) })
        }
        .flowOn(Dispatchers.Default)

    /** Sorting and spam checks read each conversation's last message; kept until it changes. */
    private val insights = LruCache<Insight.Key, Insight>(INSIGHT_CACHE)

    private class Insight(val category: MessageCategory, val spam: Boolean) {
        data class Key(val address: String, val body: String, val fromContact: Boolean, val group: Boolean)
    }

    private fun item(conversation: Conversation, rules: List<BlockRule>): ConversationItem {
        val people = conversation.addresses.map { callers.cached(it) ?: CallerInfo.unknown(it) }
        val address = conversation.addresses.singleOrNull().orEmpty()
        val fromContact = people.any { it.contactId != null }
        val body = conversation.snippet
        val key = Insight.Key(address, body, fromContact, conversation.isGroup)
        val insight = insights.get(key) ?: Insight(
            category = if (conversation.isGroup) MessageCategory.Personal else categorize(address, body, fromContact),
            spam = !fromContact && !conversation.isGroup && spamVerdict(address, body, fromContact).likelySpam,
        ).also { insights.put(key, it) }
        val blocked = !fromContact && rules.any { it.matches(address, body) }
        return ConversationItem(conversation, people, insight.category, blocked, insight.spam && !conversation.notSpam)
    }

    val searchField = TextFieldState()
    private val query = snapshotFlow { searchField.text.toString() }
    private val hits = combine(query, ui) { text, options ->
        text.trim() to
            options.searchFilters.firstNotNullOfOrNull { f -> f.messageFilter }
    }
        .distinctUntilChanged()
        // Picking a filter searches at once; typing waits for a pause.
        .debounce { (query, filter) -> if (filter != null && query.isEmpty()) 0 else SEARCH_DEBOUNCE_MS }
        .mapLatest { (query, filter) ->
            when {
                filter != null -> messages.searchBy(filter, query)
                query.length >= MIN_HIT_QUERY -> messages.search(query)
                else -> emptyList()
            }
        }
        .onStart { emit(emptyList()) }

    val uiState: StateFlow<ConversationsUiState> = combine(access, items, ui, hits, query) {
            access,
            all,
            ui,
            hits,
            query,
        ->
        val inFolder = when (folder) {
            ConversationFolder.Inbox -> all.filterNot { it.conversation.archived }
            ConversationFolder.Archived -> all.filter { it.conversation.archived }
            ConversationFolder.Trash -> all
        }
        val filters = if (folder == ConversationFolder.Inbox) {
            ConversationFilter.entries.filter { f -> f == ConversationFilter.All || inFolder.any { it.passes(f) } }
        } else {
            emptyList()
        }
        // A filter left with nothing in it falls back to all.
        val filter = ui.filter.takeIf { it in filters } ?: ConversationFilter.All
        val searchFilters = if (folder == ConversationFolder.Inbox) ui.searchFilters else emptySet()
        val chosen = inFolder.filter { item -> searchFilters.all(item::passes) }
        val messageSearch = searchFilters.any { it.messageFilter != null }
        val shown = when {
            messageSearch -> emptyList()
            query.isNotBlank() || searchFilters.isNotEmpty() -> chosen.search(query)
            folder == ConversationFolder.Inbox -> inFolder.filter { it.passes(filter) }
            else -> inFolder
        }
        ConversationsUiState(
            folder = folder,
            loading = false,
            canRead = access.first,
            isDefault = access.second,
            items = inFolder,
            shown = shown,
            hits = when {
                folder != ConversationFolder.Inbox -> emptyList()

                searchFilters.any { it.messageFilter == null } -> {
                    val threads = chosen.mapTo(HashSet()) { it.key }
                    hits.filter { it.threadId in threads }
                }

                else -> hits
            },
            filter = filter,
            filters = filters,
            archivedCount = all.count { it.conversation.archived },
            searching = ui.searching,
            query = query,
            searchFilters = searchFilters,
            // A conversation that went away (deleted elsewhere) leaves the selection.
            selected = ui.selected.filterTo(HashSet()) { id -> inFolder.any { it.key == id } },
        )
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        // Whether Parlo may read texts is known at once; only the list itself takes a moment to load.
        // Starting from "not allowed" flashed the set-up page on every open.
        access.value.let { (canRead, isDefault) ->
            ConversationsUiState(folder = folder, canRead = canRead, isDefault = isDefault)
        },
    )

    /** Called when the screen shows: the user may have granted access or changed the default app meanwhile. */
    fun refreshAccess() {
        val now = readAccess()
        if (now != access.value) {
            access.value = now
            permissions.invalidate()
        }
    }

    private fun readAccess(): Pair<Boolean, Boolean> =
        application.isGranted(Manifest.permission.READ_SMS) to SmsRole.isHeld(application)

    fun setSearching(searching: Boolean) {
        if (!searching) searchField.clearText()
        ui.update {
            it.copy(
                searching = searching,
                searchFilters = if (searching) it.searchFilters else emptySet(),
            )
        }
    }

    /** Applies a search filter; a message filter replaces the one applied before it. */
    fun addSearchFilter(filter: SearchFilter) = ui.update { state ->
        val kept = if (filter.messageFilter != null) {
            state.searchFilters.filterTo(LinkedHashSet()) { it.messageFilter == null }
        } else {
            state.searchFilters
        }
        state.copy(searchFilters = kept + filter)
    }

    fun removeSearchFilter(filter: SearchFilter) = ui.update { it.copy(searchFilters = it.searchFilters - filter) }

    fun setFilter(filter: ConversationFilter) = ui.update { it.copy(filter = filter, selected = emptySet()) }

    fun toggleSelected(threadId: Long) = ui.update {
        it.copy(selected = if (threadId in it.selected) it.selected - threadId else it.selected + threadId)
    }

    fun selectAll() = ui.update { state -> state.copy(selected = uiState.value.shown.mapTo(HashSet()) { it.key }) }

    fun clearSelection() = ui.update { it.copy(selected = emptySet()) }

    private fun takeSelection(): Set<Long> = uiState.value.selected.also { clearSelection() }

    /** Moves the selection to the trash (from the trash: deletes it for good); returns the ids, for Undo. */
    fun deleteSelected(): Set<Long> {
        val ids = takeSelection()
        viewModelScope.launch {
            if (folder == ConversationFolder.Trash) messages.deleteForever(ids) else messages.trashConversations(ids)
        }
        return ids
    }

    fun delete(threadId: Long) {
        viewModelScope.launch { messages.trashConversations(listOf(threadId)) }
    }

    /** Takes conversations back out of the trash: the undo of a delete, or Restore in the trash. */
    fun restore(threadIds: Collection<Long>) {
        viewModelScope.launch { messages.restoreConversations(threadIds) }
    }

    fun restoreSelected(): Int = takeSelection().also(::restore).size

    /** Deletes everything in the trash now. */
    fun emptyTrash() {
        val ids = uiState.value.items.map { it.key }
        viewModelScope.launch { messages.deleteForever(ids) }
    }

    /** Pins the selection, or unpins it when every selected conversation is pinned already. */
    fun togglePinSelected() {
        val items = uiState.value.selectedItems
        val pin = !items.all { it.conversation.pinned }
        takeSelection()
        viewModelScope.launch { messages.setPinned(items.map { it.key }, pin) }
    }

    fun setArchived(threadIds: Collection<Long>, archived: Boolean) {
        viewModelScope.launch { messages.setArchived(threadIds, archived) }
    }

    /** Archives the selection (unarchives it in Archived); returns the ids, for Undo. */
    fun archiveSelected(): Set<Long> = takeSelection().also { setArchived(it, folder != ConversationFolder.Archived) }

    /** Mutes the selection for good, or unmutes it when all of it is muted already. */
    fun toggleMuteSelected() {
        val items = uiState.value.selectedItems
        val mute = !items.all { it.conversation.muted }
        takeSelection()
        viewModelScope.launch { items.forEach { messages.setMuted(it.key, if (mute) Long.MAX_VALUE else null) } }
    }

    @SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun call(number: String) = callPlacer.placeCall(number)

    fun markReadSelected() {
        val ids = takeSelection()
        viewModelScope.launch { ids.forEach { messages.markRead(it) } }
    }

    @AssistedFactory
    interface Factory {
        fun create(folder: ConversationFolder): ConversationsViewModel
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 250L
        const val MIN_HIT_QUERY = 2
    }
}

/** A number that could be someone in the contacts: digits and dialling marks, no letters. */
private fun isPhoneNumber(address: String) = address.any(Char::isDigit) && address.none(Char::isLetter)

private const val PARALLEL_LOOKUPS = 8
private const val INSIGHT_CACHE = 2_000
