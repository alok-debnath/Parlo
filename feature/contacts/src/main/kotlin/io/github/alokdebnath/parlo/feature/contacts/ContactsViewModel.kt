package io.github.alokdebnath.parlo.feature.contacts

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.calllog.CallLogRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactTrashRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.data.util.isGranted
import io.github.alokdebnath.parlo.core.model.ContactSettings
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** One letter's worth of contacts in the A–Z list. */
data class ContactSection(val letter: String, val contacts: List<ContactSummary>)

data class ContactsUiState(
    val loading: Boolean = true,
    val hasPermission: Boolean = true,
    val profile: ContactSummary? = null,
    val profileLoaded: Boolean = false,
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

@OptIn(ExperimentalCoroutinesApi::class)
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
    val searchField = TextFieldState()
    private val query = snapshotFlow { searchField.text.toString() }
    private val searching = MutableStateFlow(false)
    private val selected = MutableStateFlow<Set<Long>>(emptySet())

    private val list = permission.flatMapLatest { granted ->
        if (!granted) {
            flowOf(ContactsUiState(loading = false, hasPermission = false))
        } else {
            val filters = settings.contactSettings.flatMapLatest { settings ->
                val hidden = settings.hiddenAccounts
                if (hidden.isEmpty()) {
                    flowOf(settings to emptySet<Long>())
                } else {
                    contacts.observeAccountsByContact().map { byContact ->
                        settings to byContact.filterValues { accounts -> accounts.all { it.key in hidden } }.keys
                    }
                }
            }
            contactList(
                contacts.observeContacts(),
                filters,
                contacts.observePhones(),
                contacts.observeProfile(),
                callLogPermission.flatMapLatest { if (it) callLog.observeCalls() else flowOf(emptyList()) },
                query,
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(),
        lastShown?.takeIf { permission.value && it.settings == settings.snapshot.value?.contacts }
            ?.let { if (callLogPermission.value) it else it.copy(frequent = emptyList()) }
            ?: ContactsUiState(loading = permission.value, hasPermission = permission.value),
    )

    val uiState: StateFlow<ContactsUiState> = combine(list, searching, selected) { list, searching, selected ->
        list.copy(searching = searching, selected = selected)
    }.onEach { state ->
        if (!state.hasPermission) {
            lastShown = null
        } else if (!state.loading && !state.hasQuery) {
            lastShown = state.copy(selected = emptySet(), query = "", searching = false)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        list.value,
    )

    fun refreshPermission() {
        permission.value = hasPermission()
        callLogPermission.value = hasCallLogPermission()
    }

    private fun hasCallLogPermission() = context.isGranted(Manifest.permission.READ_CALL_LOG)

    fun setSearching(value: Boolean) {
        searching.value = value
        if (!value) searchField.clearText()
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
        appScope.deleteWithUndo(contacts, trash, ids, onDeleted, onFailed)
    }

    @SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun call(number: String) = callPlacer.placeCall(number)

    suspend fun export(uri: Uri): Int = contacts.exportVCard(uri, selected.value)

    private fun hasPermission() = context.isGranted(Manifest.permission.READ_CONTACTS)

    private companion object {
        /** The list last shown, kept for the life of the process. */
        @Volatile var lastShown: ContactsUiState? = null
    }
}
