package io.github.alokdebnath.parlo.feature.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.messaging.MessagesRepository
import io.github.alokdebnath.parlo.core.model.SearchQuery
import io.github.alokdebnath.parlo.core.model.samePhoneNumber
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Someone to write to: a contact's number, or a number typed in. */
data class Recipient(val number: String, val name: String? = null, val photoUri: String? = null)

data class NewConversationUiState(
    val query: String = "",
    val recipients: List<Recipient> = emptyList(),
    val suggestions: List<Recipient> = emptyList(),
    /** The typed text read as a number, offered as a recipient of its own. */
    val typedNumber: String? = null,
)

@HiltViewModel
class NewConversationViewModel @Inject constructor(
    contacts: ContactsRepository,
    private val messages: MessagesRepository,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val recipients = MutableStateFlow<List<Recipient>>(emptyList())

    private val everyone = combine(contacts.observeContacts(), contacts.observePhones()) { people, phones ->
        val byId = people.associateBy { it.id }
        phones.mapNotNull { phone ->
            byId[phone.contactId]?.let { Recipient(phone.number, it.name, it.photoUri) }
        }.distinctBy { it.name to it.number.filter(Char::isDigit) }
    }

    val uiState: StateFlow<NewConversationUiState> = combine(everyone, query, recipients) { all, raw, chosen ->
        val search = SearchQuery.parse(raw)
        val matches = if (search == null) {
            all
        } else {
            all.filter { search.matchesNumber(it.number) || (it.name?.let(search::nameMatch) != null) }
        }
        NewConversationUiState(
            query = raw,
            recipients = chosen,
            suggestions = matches.filterNot { person -> chosen.any { samePhoneNumber(it.number, person.number) } },
            typedNumber = raw.trim().takeIf { isDialable(it) && chosen.none { c -> samePhoneNumber(c.number, it) } },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NewConversationUiState())

    fun setQuery(text: String) = query.update { text }

    fun add(recipient: Recipient) {
        recipients.update { list ->
            val known = list.any { samePhoneNumber(it.number, recipient.number) }
            if (known) list else list + recipient
        }
        query.value = ""
    }

    fun remove(recipient: Recipient) = recipients.update { it - recipient }

    private var starting = false

    /**
     * Finds or starts the conversation with everyone chosen (and a number still typed), then hands
     * its id to [onReady]; [onFailed] when Parlo may not start one (it isn't the messaging app).
     * A second tap while the first is under way does nothing.
     */
    fun start(onReady: (threadId: Long) -> Unit, onFailed: () -> Unit) {
        val state = uiState.value
        val people = (state.recipients.map { it.number } + listOfNotNull(state.typedNumber)).distinct()
        if (people.isEmpty() || starting) return
        starting = true
        viewModelScope.launch {
            runCatching { messages.threadIdFor(people) }
                .onSuccess(onReady)
                .onFailure { onFailed() }
            starting = false
        }
    }
}
