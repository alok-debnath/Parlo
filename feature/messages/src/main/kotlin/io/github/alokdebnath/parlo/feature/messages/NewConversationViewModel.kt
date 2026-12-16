package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.messaging.MessagesRepository
import io.github.alokdebnath.parlo.core.model.SearchQuery
import io.github.alokdebnath.parlo.core.model.samePhoneNumber
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Someone to write to: a contact's number, or a number typed in. */
data class Recipient(val number: String, val name: String? = null, val photoUri: String? = null)

data class NewConversationUiState(
    val recipients: List<Recipient> = emptyList(),
    val suggestions: List<Recipient> = emptyList(),
)

@HiltViewModel
class NewConversationViewModel @Inject constructor(
    contacts: ContactsRepository,
    private val messages: MessagesRepository,
) : ViewModel() {
    val searchField = TextFieldState()
    private val query = snapshotFlow { searchField.text.toString() }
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
            recipients = chosen,
            suggestions = matches.filterNot { person -> chosen.any { samePhoneNumber(it.number, person.number) } },
        )
    }.flowOn(
        Dispatchers.Default,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NewConversationUiState())

    internal fun typedNumber(raw: String, chosen: List<Recipient>) =
        raw.trim().takeIf { isDialable(it) && chosen.none { c -> samePhoneNumber(c.number, it) } }

    fun addTypedNumber() {
        typedNumber(searchField.text.toString(), recipients.value)?.let { add(Recipient(it)) }
    }

    fun add(recipient: Recipient) {
        recipients.update { list ->
            val known = list.any { samePhoneNumber(it.number, recipient.number) }
            if (known) list else list + recipient
        }
        searchField.clearText()
    }

    fun remove(recipient: Recipient) = recipients.update { it - recipient }

    private var starting = false

    /**
     * Finds or starts the conversation with everyone chosen (and a number still typed), then hands
     * its id to [onReady]; [onFailed] when Parlo may not start one (it isn't the messaging app).
     * A second tap while the first is under way does nothing.
     */
    fun start(onReady: (threadId: Long) -> Unit, onFailed: () -> Unit) {
        val chosen = recipients.value
        val people = chosen.map { it.number } + listOfNotNull(typedNumber(searchField.text.toString(), chosen))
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
