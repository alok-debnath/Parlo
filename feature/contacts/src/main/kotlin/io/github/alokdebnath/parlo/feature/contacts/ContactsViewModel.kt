package io.github.alokdebnath.parlo.feature.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSettings
import io.github.alokdebnath.parlo.core.model.ContactSummary
import java.text.Normalizer
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One letter's worth of contacts in the A–Z list. */
data class ContactSection(val letter: String, val contacts: List<ContactSummary>)

data class ContactsUiState(
    val loading: Boolean = true,
    val hasPermission: Boolean = true,
    val profile: ContactSummary? = null,
    val favourites: List<ContactSummary> = emptyList(),
    val sections: List<ContactSection> = emptyList(),
    val total: Int = 0,
    val query: String = "",
    val searching: Boolean = false,
    val selected: Set<Long> = emptySet(),
    val settings: ContactSettings = ContactSettings(),
) {
    val selecting: Boolean get() = selected.isNotEmpty()
}

@HiltViewModel
class ContactsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val contacts: ContactsRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val permission = MutableStateFlow(hasPermission())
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
                ContactsData(list, phones, profile)
            }
        }
    }

    private data class ContactsData(
        val contacts: List<ContactSummary> = emptyList(),
        val phones: List<ContactPhone> = emptyList(),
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

    val uiState: StateFlow<ContactsUiState> = combine(
        data,
        combine(query, searching, selected, ::Triple),
        settings.contactSettings,
        permission,
        hiddenContacts,
    ) { data, (query, searching, selected), settings, granted, hidden ->
        val shown = if (hidden.isEmpty()) data.contacts else data.contacts.filterNot { it.id in hidden }
        val visible = shown.filter { it.matches(query, data.phones) }
        val name: (ContactSummary) -> String = { if (settings.sortByFamilyName) it.nameAlternative else it.name }
        ContactsUiState(
            loading = false,
            hasPermission = granted,
            profile = data.profile,
            favourites = if (query.isBlank()) shown.filter { it.starred } else emptyList(),
            sections = visible.sortedBy {
                name(it).lowercase()
            }.groupBy { indexLetter(name(it)) }.map { (letter, list) -> ContactSection(letter, list) },
            total = shown.size,
            query = query,
            searching = searching,
            selected = selected,
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContactsUiState())

    fun refreshPermission() {
        permission.value = hasPermission()
    }

    fun setQuery(value: String) = query.update { value }

    fun setSearching(value: Boolean) {
        searching.value = value
        if (!value) query.value = ""
    }

    fun toggleSelected(id: Long) = selected.update { if (id in it) it - id else it + id }

    fun clearSelection() = selected.update { emptySet() }

    fun deleteSelected() {
        val ids = selected.value
        selected.value = emptySet()
        viewModelScope.launch { contacts.delete(ids) }
    }

    suspend fun writableAccounts(): List<ContactAccount> = contacts.writableAccounts()

    suspend fun import(uri: Uri, account: ContactAccount?): Int = contacts.importVCard(uri, account)

    suspend fun export(uri: Uri): Int = contacts.exportVCard(uri, selected.value)

    private fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
        PackageManager.PERMISSION_GRANTED
}

/** The index letter for a name: its first letter without accents, or # for anything else. */
internal fun indexLetter(name: String): String {
    val first = name.trim().firstOrNull() ?: return "#"
    val plain = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).firstOrNull() ?: return "#"
    return if (plain.isLetter()) plain.uppercaseChar().toString() else "#"
}

private fun ContactSummary.matches(query: String, phones: List<ContactPhone>): Boolean {
    if (query.isBlank()) return true
    if (name.contains(query, ignoreCase = true)) return true
    val digits = query.filter(Char::isDigit)
    return digits.length >= 2 && phones.any { it.contactId == id && it.digits.contains(digits) }
}
