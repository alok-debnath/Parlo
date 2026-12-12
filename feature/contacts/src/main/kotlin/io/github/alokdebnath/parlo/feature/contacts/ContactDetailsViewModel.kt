package io.github.alokdebnath.parlo.feature.contacts

import android.annotation.SuppressLint
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.contacts.ContactGroupsRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.model.ContactDetails
import io.github.alokdebnath.parlo.core.model.ContactGroup
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ContactDetailsUiState(
    val loading: Boolean = true,
    val contact: ContactDetails? = null,
    val groups: List<ContactGroup> = emptyList(),
)

@HiltViewModel(assistedFactory = ContactDetailsViewModel.Factory::class)
class ContactDetailsViewModel @AssistedInject constructor(
    @Assisted private val contactId: Long,
    private val contacts: ContactsRepository,
    groups: ContactGroupsRepository,
    private val callPlacer: CallPlacer,
) : ViewModel() {
    val uiState: StateFlow<ContactDetailsUiState> = combine(
        contacts.observeContact(contactId),
        groups.observeGroups(),
    ) {
            contact,
            groups,
        ->
        ContactDetailsUiState(
            loading = false,
            contact = contact,
            groups = groups.filter { contact != null && it.id in contact.groupIds },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContactDetailsUiState())

    @SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun call(number: String) = callPlacer.placeCall(number)

    fun toggleStarred() {
        val contact = uiState.value.contact ?: return
        viewModelScope.launch { contacts.setStarred(contact.id, !contact.starred) }
    }

    fun setRingtone(uri: String?) {
        viewModelScope.launch { contacts.setRingtone(contactId, uri) }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            contacts.delete(listOf(contactId))
            onDone()
        }
    }

    suspend fun vCard(): String? = contacts.vCardOf(contactId)

    @AssistedFactory
    interface Factory {
        fun create(contactId: Long): ContactDetailsViewModel
    }
}
