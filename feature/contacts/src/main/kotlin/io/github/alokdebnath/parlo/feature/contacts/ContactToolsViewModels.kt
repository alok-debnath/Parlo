package io.github.alokdebnath.parlo.feature.contacts

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.contacts.ContactGroupsRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactTrashRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactGroup
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.DuplicateSet
import io.github.alokdebnath.parlo.core.model.TrashedContact
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ContactGroupsViewModel @Inject constructor(private val groups: ContactGroupsRepository) : ViewModel() {
    val groupList: StateFlow<List<ContactGroup>?> = groups.observeGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun create(title: String) {
        viewModelScope.launch { groups.create(title, null) }
    }
}

@HiltViewModel(assistedFactory = ContactGroupViewModel.Factory::class)
class ContactGroupViewModel @AssistedInject constructor(
    @Assisted private val groupId: Long,
    private val groups: ContactGroupsRepository,
    private val contacts: ContactsRepository,
) : ViewModel() {
    /** Null until the first read, so the page doesn't flash "No members". */
    val members: StateFlow<List<ContactSummary>?> = groups.observeMembers(groupId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _everyone = MutableStateFlow<List<ContactSummary>?>(null)

    /** Every contact, for the member picker; empty until [loadEveryone] is called. */
    val everyone: StateFlow<List<ContactSummary>?> = _everyone.asStateFlow()

    /** Reads the whole contact list, only when the picker opens. */
    fun loadEveryone() {
        viewModelScope.launch {
            // A failed read leaves an empty list, so the picker never sits on its skeleton.
            _everyone.value = runCatching { contacts.observeContacts().first() }.getOrDefault(emptyList())
        }
    }

    fun rename(title: String) {
        viewModelScope.launch { groups.rename(groupId, title) }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            groups.delete(groupId)
            onDone()
        }
    }

    fun setMembers(ids: Set<Long>) {
        // Not loaded yet: members would read as empty and every one would be added again.
        val current = members.value?.map { it.id }?.toSet() ?: return
        viewModelScope.launch {
            groups.addMembers(groupId, ids - current)
            groups.removeMembers(groupId, current - ids)
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(groupId: Long): ContactGroupViewModel
    }
}

@HiltViewModel
class ContactTrashViewModel @Inject constructor(private val trash: ContactTrashRepository) : ViewModel() {
    val items: StateFlow<List<TrashedContact>?> = trash.observeTrash()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { trash.purgeExpired() }
    }

    fun restore(id: Long) {
        viewModelScope.launch { trash.restore(listOf(id)) }
    }

    fun deleteForever(id: Long) {
        viewModelScope.launch { trash.deleteForever(listOf(id)) }
    }

    fun emptyTrash() {
        viewModelScope.launch { trash.deleteForever(items.value.orEmpty().map { it.id }) }
    }
}

@HiltViewModel
class ContactDuplicatesViewModel @Inject constructor(private val contacts: ContactsRepository) : ViewModel() {
    val sets: StateFlow<List<DuplicateSet>?> = contacts.observeDuplicates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun merge(set: DuplicateSet) {
        viewModelScope.launch { contacts.merge(set.contacts.map { it.id }) }
    }

    fun mergeAll() {
        viewModelScope.launch { sets.value.orEmpty().forEach { contacts.merge(it.contacts.map { c -> c.id }) } }
    }
}

@HiltViewModel
class ManageContactsViewModel @Inject constructor(
    private val contacts: ContactsRepository,
    trash: ContactTrashRepository,
) : ViewModel() {
    val duplicateSets: StateFlow<Int?> = contacts.observeDuplicates().map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val trashed: StateFlow<Int?> = trash.observeTrash().map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun writableAccounts(): List<ContactAccount> = contacts.writableAccounts()

    suspend fun import(uri: Uri, account: ContactAccount?): Int = contacts.importVCard(uri, account)

    /** Writes every contact on the phone to [uri]; an empty id list means all. */
    suspend fun exportAll(uri: Uri): Int = contacts.exportVCard(uri)
}
