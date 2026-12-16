package io.github.alokdebnath.parlo.feature.contacts

import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSettings
import io.github.alokdebnath.parlo.core.model.ContactSummary
import io.github.alokdebnath.parlo.core.model.SearchQuery
import java.text.Collator
import java.text.Normalizer
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.yield

/** Only names and visibility settings block the first page. The other providers can finish in any order. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun contactList(
    contacts: Flow<List<ContactSummary>>,
    filters: Flow<Pair<ContactSettings, Set<Long>>>,
    phones: Flow<List<ContactPhone>>,
    profile: Flow<ContactSummary?>,
    calls: Flow<List<CallLogEntry>>,
    query: Flow<String>,
): Flow<ContactsUiState> {
    val directory = combine(contacts, filters) { all, (settings, hidden) ->
        Directory(all.withoutHidden(hidden), settings)
    }
    val numbers = phones.map { PhoneIndex(it) }.onStart { emit(PhoneIndex(emptyList(), loaded = false)) }
    val data = combine(directory, numbers, calls.onStart { emit(emptyList()) }) { book, numbers, calls ->
        val frequent = if (calls.isEmpty() || numbers.byId.isEmpty()) {
            emptyList()
        } else {
            val ids = frequentContacts(
                calls,
                numbers.byId,
                System.currentTimeMillis(),
                exclude = book.favourites.mapTo(HashSet()) { it.id },
            )
            val byId = book.contacts.associateBy { it.id }
            ids.mapNotNull(byId::get)
        }
        BookData(book, numbers, frequent)
    }
    val listed = combine(data, query, ::Pair).mapLatest { (data, raw) ->
        // Let combine keep accepting edits while this scan runs.
        yield()
        data.list(raw)
    }
    val card = profile.map { Profile(it) }.onStart { emit(Profile(null, loaded = false)) }
    return combine(listed, card) { list, profile ->
        list.copy(profile = profile.contact, profileLoaded = profile.loaded)
    }
}

private class Profile(val contact: ContactSummary?, val loaded: Boolean = true)

private class PhoneIndex(phones: List<ContactPhone>, val loaded: Boolean = true) {
    val byId = phones.groupBy { it.contactId }
    val first = byId.mapValues { (_, phones) -> phones.first().number }
}

private class Directory(val contacts: List<ContactSummary>, val settings: ContactSettings) {
    val index by lazy {
        ContactIndex(contacts) { if (settings.familyNameFirst) it.nameAlternative else it.name }
    }
    val favourites = contacts.filter { it.starred }

    // The provider already sorts by SORT_KEY_PRIMARY. Only family-name order needs a second sort.
    private val ordered = if (settings.sortByFamilyName) {
        contacts.sortedWith(compareBy(Collator.getInstance()) { it.nameAlternative })
    } else {
        contacts
    }
    val sections = ordered.groupBy { indexLetter(if (settings.sortByFamilyName) it.nameAlternative else it.name) }
        .map { (letter, list) -> ContactSection(letter, list) }
}

private class BookData(val book: Directory, val phones: PhoneIndex, val frequent: List<ContactSummary>) {
    suspend fun list(raw: String): ContactsUiState {
        val query = SearchQuery.parse(raw)
        val results = if (query == null) {
            emptyList()
        } else {
            book.index.match(phones.byId, query, coroutineContext)
        }
        return ContactsUiState(
            loading = query?.searchesNumbers == true && !phones.loaded && results.isEmpty(),
            favourites = if (query == null) book.favourites else emptyList(),
            frequent = if (query == null) frequent else emptyList(),
            sections = if (query == null) book.sections else emptyList(),
            results = results,
            numbers = phones.first,
            total = book.contacts.size,
            query = raw,
            settings = book.settings,
        )
    }
}

private fun List<ContactSummary>.withoutHidden(hidden: Set<Long>) =
    if (hidden.isEmpty()) this else filterNot { it.id in hidden }

/** The index letter for a name: its first letter without accents, or # for anything else. */
internal fun indexLetter(name: String): String {
    val first = name.trim().firstOrNull() ?: return "#"
    val plain = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).firstOrNull() ?: return "#"
    return if (plain.isLetter()) plain.uppercaseChar().toString() else "#"
}
