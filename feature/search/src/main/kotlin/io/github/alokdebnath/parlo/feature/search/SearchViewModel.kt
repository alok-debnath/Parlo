package io.github.alokdebnath.parlo.feature.search

import android.annotation.SuppressLint
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.calllog.CallLogRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class SearchViewModel @Inject constructor(
    contacts: ContactsRepository,
    callLog: CallLogRepository,
    private val callPlacer: CallPlacer,
) : ViewModel() {
    @SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun call(number: String) {
        if (number.isNotBlank()) callPlacer.placeCall(number)
    }

    private val query = MutableStateFlow("")

    // Rebuilt only when contacts or calls change, so a keystroke just scans it.
    @OptIn(FlowPreview::class)
    private val index = combine(
        contacts.observeContacts(),
        contacts.observePhones(),
        callLog.observeCalls(),
        ::SearchIndex,
    ).debounce(INDEX_DEBOUNCE_MILLIS)

    /** Null while the query is blank, so the screen shows its starting state. */
    @OptIn(FlowPreview::class)
    internal val results: StateFlow<SearchResults?> = combine(
        index,
        // Clearing the field answers at once; typing waits for a pause.
        query.debounce { if (it.isBlank()) 0L else DEBOUNCE_MILLIS }.distinctUntilChanged(),
    ) { index, text -> if (text.isBlank()) null else index.search(text) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    fun onQueryChange(text: String) {
        query.value = text
    }
}

private const val DEBOUNCE_MILLIS = 150L
private const val INDEX_DEBOUNCE_MILLIS = 300L
private const val STOP_TIMEOUT_MILLIS = 5_000L
