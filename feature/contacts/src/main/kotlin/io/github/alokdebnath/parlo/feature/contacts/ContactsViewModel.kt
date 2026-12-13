package io.github.alokdebnath.parlo.feature.contacts

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.calllog.CallLogRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactTrashRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSettings
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.SearchQuery
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import java.text.Collator
import java.text.Normalizer
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One letter's worth of contacts in the A–Z list. */
data class ContactSection(val letter: String, val contacts: List<ContactSummary>)

data class ContactsUiState(
    val loading: Boolean = true,
    val hasPermission: Boolean = true,
    val profile: ContactSummary? = null,
    val favourites: List<ContactSummary> = emptyList(),
    /** One UI's "Frequently contacted": who you've called or been called by most lately. */
    val frequent: List<ContactSummary> = emptyList(),
    val sections: List<ContactSection> = emptyList(),
    /** While searching: the contacts that match, best match first; [sections] is empty then. */
    val results: List<ContactMatch> = emptyList(),
    val total: Int = 0,
    val query: String = "",
    val searching: Boolean = false,
    val selected: Set<Long> = emptySet(),
    /** The number swipe-to-call dials, by contact id. */
    val numbers: Map<Long, String> = emptyMap(),
    val settings: ContactSettings = ContactSettings(),
) {
    val selecting: Boolean get() = selected.isNotEmpty()

    /** True while a search is typed: the list shows ranked [results], not the A-Z list. */
    val hasQuery: Boolean get() = query.isNotBlank()

    /** Every contact in the list as it is now, in order. */
    val visibleIds: List<Long>
        get() = if (hasQuery) results.map { it.contact.id } else sections.flatMap { s -> s.contacts.map { it.id } }
}

@HiltViewModel
class ContactsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val contacts: ContactsRepository,
    private val trash: ContactTrashRepository,
    private val settings: SettingsRepository,
    private val callPlacer: CallPlacer,
    @ApplicationScope private val appScope: CoroutineScope,
    callLog: CallLogRepository,
) : ViewModel() {
    private val permission = MutableStateFlow(hasPermission())

    /** Call history feeds Frequently contacted; re-checked on resume, as granting it fires no change. */
    private val callLogPermission = MutableStateFlow(hasCallLogPermission())
    private val query = MutableStateFlow("")
    private val searching = MutableStateFlow(false)
    private val selected = MutableStateFlow<Set<Long>>(emptySet())

    private val data = permission.flatMapLatest { granted ->
        if (!granted) {
            flowOf(ContactsData())
        } else {
            combine(contacts.observeContacts(), contacts.observePhones(), contacts.observeProfile()) {
                    list,
                    phones,
                    profile,
                ->
                ContactsData(list, phones.groupBy { it.contactId }, profile)
            }
        }
    }

    private class ContactsData(
        val contacts: List<ContactSummary> = emptyList(),
        val phones: Map<Long, List<ContactPhone>> = emptyMap(),
        val profile: ContactSummary? = null,
    )

    /** Contact ids hidden because all their accounts are hidden in Settings. */
    private val hiddenContacts = settings.contactSettings
        .map { it.hiddenAccounts }
        .distinctUntilChanged()
        .flatMapLatest { hidden ->
            if (hidden.isEmpty()) {
                flowOf(emptySet())
            } else {
                contacts.observeAccountsByContact().map { byContact ->
                    byContact.filterValues { accounts -> accounts.all { it.key in hidden } }.keys
                }
            }
        }

    /** What the list shows. Sorting and matching run off the main thread, and not on selection changes. */
    private val listModel: StateFlow<ListModel> = combine(
        data,
        query,
        settings.contactSettings,
        hiddenContacts,
    ) { data, query, settings, hidden ->
        val shown = if (hidden.isEmpty()) data.contacts else data.contacts.filterNot { it.id in hidden }
        val name: (ContactSummary) -> String = { if (settings.sortByFamilyName) it.nameAlternative else it.name }
        val parsed = SearchQuery.parse(query)
        val collator = Collator.getInstance()
        ListModel(
            profile = data.profile,
            // A search is about finding someone: the profile, favourites and frequent step aside.
            favourites = if (parsed == null) shown.filter { it.starred } else emptyList(),
            sections = if (parsed == null) {
                shown.sortedWith(compareBy(collator) { name(it) })
                    .groupBy { indexLetter(name(it)) }
                    .map { (letter, list) -> ContactSection(letter, list) }
            } else {
                emptyList()
            },
            results = if (parsed == null) {
                emptyList()
            } else {
                matchContacts(shown, data.phones, parsed) {
                    if (settings.familyNameFirst) it.nameAlternative else it.name
                }
            },
            numbers = data.phones.mapValues { (_, phones) -> phones.first().number },
            total = shown.size,
            query = query,
            settings = settings,
            loaded = true,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListModel())

    private class ListModel(
        val profile: ContactSummary? = null,
        val favourites: List<ContactSummary> = emptyList(),
        val sections: List<ContactSection> = emptyList(),
        val results: List<ContactMatch> = emptyList(),
        val numbers: Map<Long, String> = emptyMap(),
        val total: Int = 0,
        val query: String = "",
        val settings: ContactSettings = ContactSettings(),
        val loaded: Boolean = false,
    )

    private val frequentGranted: Flow<Boolean> =
        combine(permission, callLogPermission) { contacts, calls -> contacts && calls }.distinctUntilChanged()

    /**
     * Who you've called or been called by most in the last month. Its own flow, so a new call
     * doesn't re-sort the whole contact list; read only with contacts permission.
     */
    private val frequentlyContacted: Flow<List<ContactSummary>> = frequentGranted.flatMapLatest { granted ->
        if (!granted) {
            flowOf(emptyList())
        } else {
            combine(data, hiddenContacts, callLog.observeCalls()) { data, hidden, calls ->
                val shown = if (hidden.isEmpty()) data.contacts else data.contacts.filterNot { it.id in hidden }
                val byId = shown.associateBy { it.id }
                frequentContacts(
                    calls = calls,
                    phones = data.phones,
                    nowMillis = System.currentTimeMillis(),
                    exclude = shown.filter { it.starred }.mapTo(HashSet()) { it.id },
                ).mapNotNull(byId::get)
            }
        }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    /** [frequentlyContacted], null until it is first read. */
    private val frequent: Flow<List<ContactSummary>?> = flow {
        emit(null)
        emitAll(frequentlyContacted)
    }

    val uiState: StateFlow<ContactsUiState> = combine(
        listModel,
        searching,
        selected,
        permission,
        frequent,
    ) { list, searching, selected, granted, frequent ->
        ContactsUiState(
            // Frequently contacted is part of the first load, so it never pushes the list down later.
            loading = !list.loaded || frequent == null,
            hasPermission = granted,
            profile = list.profile,
            favourites = list.favourites,
            frequent = if (list.query.isBlank()) frequent.orEmpty() else emptyList(),
            sections = list.sections,
            results = list.results,
            numbers = list.numbers,
            total = list.total,
            query = list.query,
            searching = searching,
            selected = selected,
            settings = list.settings,
        )
    }.onEach { state ->
        if (!state.loading &&
            !state.hasQuery
        ) {
            lastShown = state.copy(selected = emptySet(), query = "", searching = false)
        }
    }
        // Back on the tab, the list it last showed is there at once while it refreshes.
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            lastShown?.takeIf { hasPermission() } ?: ContactsUiState(),
        )

    fun refreshPermission() {
        permission.value = hasPermission()
        callLogPermission.value = hasCallLogPermission()
    }

    private fun hasCallLogPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED

    fun setQuery(value: String) = query.update { value }

    fun setSearching(value: Boolean) {
        searching.value = value
        if (!value) query.value = ""
    }

    fun toggleSelected(id: Long) = selected.update { if (id in it) it - id else it + id }

    /** Selects every contact in the list, or none when they are all selected already. */
    fun toggleAll() {
        val all = uiState.value.visibleIds.toSet()
        selected.update { if (it.containsAll(all)) emptySet() else all }
    }

    fun clearSelection() = selected.update { emptySet() }

    /** Selects the contact while selecting, otherwise opens it. */
    fun onContactClick(id: Long, open: (Long) -> Unit) {
        if (selected.value.isEmpty()) open(id) else toggleSelected(id)
    }

    /**
     * Moves the selected contacts to the trash. Then [onDeleted] hears how many and how to undo
     * exactly that, or [onFailed] runs when nothing could be deleted. Both run on the main thread.
     */
    fun deleteSelected(onDeleted: (count: Int, undo: () -> Unit) -> Unit, onFailed: () -> Unit) {
        val ids = selected.value
        selected.value = emptySet()
        appScope.launch {
            val trashed = contacts.delete(ids)
            withContext(Dispatchers.Main.immediate) {
                if (trashed.isEmpty()) {
                    onFailed()
                } else {
                    onDeleted(trashed.size) { appScope.launch { trash.restore(trashed) } }
                }
            }
        }
    }

    @SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun call(number: String) = callPlacer.placeCall(number)

    suspend fun export(uri: Uri): Int = contacts.exportVCard(uri, selected.value)

    private fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
        PackageManager.PERMISSION_GRANTED

    private companion object {
        /** The list last shown, kept for the life of the process. */
        @Volatile var lastShown: ContactsUiState? = null
    }
}

/** The index letter for a name: its first letter without accents, or # for anything else. */
internal fun indexLetter(name: String): String {
    val first = name.trim().firstOrNull() ?: return "#"
    val plain = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).firstOrNull() ?: return "#"
    return if (plain.isLetter()) plain.uppercaseChar().toString() else "#"
}
