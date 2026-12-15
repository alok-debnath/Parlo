package io.github.alokdebnath.parlo.feature.messages

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.util.PermissionsChanged
import io.github.alokdebnath.parlo.core.data.util.isGranted
import io.github.alokdebnath.parlo.core.messaging.BlockRules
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which conversations a list shows. */
enum class ConversationFolder { Inbox, Archived, Trash }

/** A filter over the inbox, by what the conversation's latest message is. */
enum class ConversationFilter { All, Personal, Codes, Transactions, Updates, Offers, Blocked }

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
    val selected: Set<Long> = emptySet(),
) {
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
        val query: String = "",
        val selected: Set<Long> = emptySet(),
        val filter: ConversationFilter = ConversationFilter.All,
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
        .map { (conversations, rules) ->
            conversations.map { conversation ->
                val people = conversation.addresses.map { callers.lookup(it) }
                val address = conversation.addresses.singleOrNull().orEmpty()
                val fromContact = people.any { it.contactId != null }
                val body = conversation.snippet
                val category = if (conversation.isGroup) {
                    MessageCategory.Personal
                } else {
                    categorize(
                        address,
                        body,
                        fromContact,
                    )
                }
                val blocked = !fromContact && rules.any { it.matches(address, body) }
                val spam = !fromContact && !conversation.isGroup && !conversation.notSpam &&
                    spamVerdict(address, body, fromContact).likelySpam
                ConversationItem(conversation, people, category, blocked, spam)
            }
        }

    private val hits = ui.map { it.query.trim() }
        .distinctUntilChanged()
        .debounce(SEARCH_DEBOUNCE_MS)
        .mapLatest { query -> if (query.length >= MIN_HIT_QUERY) messages.search(query) else emptyList() }
        .onStart { emit(emptyList()) }

    val uiState: StateFlow<ConversationsUiState> = combine(access, items, ui, hits) { access, all, ui, hits ->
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
        val shown = when {
            ui.query.isNotBlank() -> inFolder.search(ui.query)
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
            hits = hits,
            filter = filter,
            filters = filters,
            archivedCount = all.count { it.conversation.archived },
            searching = ui.searching,
            query = ui.query,
            // A conversation that went away (deleted elsewhere) leaves the selection.
            selected = ui.selected.filterTo(HashSet()) { id -> inFolder.any { it.key == id } },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConversationsUiState(folder = folder))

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

    fun setSearching(searching: Boolean) = ui.update {
        it.copy(searching = searching, query = if (searching) it.query else "")
    }

    fun setQuery(query: String) = ui.update { it.copy(query = query) }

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
