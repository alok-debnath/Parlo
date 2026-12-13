package io.github.alokdebnath.parlo.feature.contacts

import android.annotation.SuppressLint
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.blocking.BlockedNumbersRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactGroupsRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactTrashRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.model.ContactDetails
import io.github.alokdebnath.parlo.core.model.ContactGroup
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ContactDetailsUiState(
    val loading: Boolean = true,
    val deleting: Boolean = false,
    val contact: ContactDetails? = null,
    val groups: List<ContactGroup> = emptyList(),
    /** True when every number of the contact is on the block list. */
    val blocked: Boolean = false,
)

@HiltViewModel(assistedFactory = ContactDetailsViewModel.Factory::class)
class ContactDetailsViewModel @AssistedInject constructor(
    @Assisted private val contactId: Long,
    private val contacts: ContactsRepository,
    private val trash: ContactTrashRepository,
    groups: ContactGroupsRepository,
    private val callPlacer: CallPlacer,
    private val blocking: BlockedNumbersRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    /** True from the delete until the screen leaves, so the contact vanishing doesn't pop the screen early. */
    private val deleting = MutableStateFlow(false)

    private val contact = contacts.observeContact(contactId)

    private val blockedNumbers = contact
        .map { it?.phones?.map { phone -> phone.value }.orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest(blocking::observeBlockedAmong)

    val uiState: StateFlow<ContactDetailsUiState> = combine(contact, groups.observeGroups(), blockedNumbers, deleting) {
            contact,
            groups,
            blocked,
            deleting,
        ->
        ContactDetailsUiState(
            loading = false,
            deleting = deleting,
            contact = contact,
            groups = groups.filter { contact != null && it.id in contact.groupIds },
            blocked = contact != null && contact.phones.isNotEmpty() && contact.phones.all { it.value in blocked },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContactDetailsUiState())

    init {
        // Read now so the editor, if opened from here, draws its real form on its first frame.
        viewModelScope.launch { contacts.loadDraft(contactId) }
    }

    @SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun call(number: String) = callPlacer.placeCall(number)

    fun toggleStarred() {
        val contact = uiState.value.contact ?: return
        viewModelScope.launch { contacts.setStarred(contact.id, !contact.starred) }
    }

    /** Blocks or unblocks every number of the contact. */
    fun setBlocked(blocked: Boolean) {
        val numbers = uiState.value.contact?.phones?.map { it.value }.orEmpty()
        viewModelScope.launch {
            if (blocked) blocking.blockAll(numbers) else numbers.forEach { blocking.unblock(it) }
        }
    }

    fun setRingtone(uri: String?) {
        viewModelScope.launch { contacts.setRingtone(contactId, uri) }
    }

    /**
     * Moves the contact to the trash. [onDeleted] gets how to undo it, or [onFailed] runs when it
     * could not be deleted; either runs once, on the main thread, with this screen still open.
     */
    fun delete(onDeleted: (undo: () -> Unit) -> Unit, onFailed: () -> Unit) {
        deleting.value = true
        appScope.launch {
            val trashed = contacts.delete(listOf(contactId))
            withContext(Dispatchers.Main.immediate) {
                if (trashed.isEmpty()) {
                    deleting.value = false
                    onFailed()
                } else {
                    onDeleted { appScope.launch { trash.restore(trashed) } }
                }
            }
        }
    }

    suspend fun vCard(): String? = contacts.vCardOf(contactId)

    @AssistedFactory
    interface Factory {
        fun create(contactId: Long): ContactDetailsViewModel
    }
}
