package io.github.alokdebnath.parlo.feature.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.contacts.ContactGroupsRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactTrashRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.model.ContactGroup
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.DuplicateSet
import io.github.alokdebnath.parlo.core.model.TrashedContact
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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

data class GroupUiState(
    val members: List<ContactSummary> = emptyList(),
    val everyone: List<ContactSummary> = emptyList(),
)

@HiltViewModel(assistedFactory = ContactGroupViewModel.Factory::class)
class ContactGroupViewModel @AssistedInject constructor(
    @Assisted private val groupId: Long,
    private val groups: ContactGroupsRepository,
    contacts: ContactsRepository,
) : ViewModel() {
    val uiState: StateFlow<GroupUiState> = combine(
        groups.observeMembers(groupId),
        contacts.observeContacts(),
        ::GroupUiState,
    )
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroupUiState())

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
        val current = uiState.value.members.map { it.id }.toSet()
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
