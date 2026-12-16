package io.github.alokdebnath.parlo.feature.contacts

import io.github.alokdebnath.parlo.core.model.ContactPhone
import io.github.alokdebnath.parlo.core.model.ContactSettings
import io.github.alokdebnath.parlo.core.model.ContactSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContactListTest {
    private val ada = ContactSummary(1, "a", "Ada", "Lovelace", null, true, true)
    private val grace = ContactSummary(2, "g", "Grace", "Hopper", null, false, true)
    private val filters = MutableSharedFlow<Pair<ContactSettings, Set<Long>>>()
    private val phones = MutableSharedFlow<List<ContactPhone>>()
    private val profile = MutableSharedFlow<ContactSummary?>()
    private val query = MutableStateFlow("")
    private val states = mutableListOf<ContactsUiState>()
    private val list = contactList(flowOf(listOf(ada, grace)), filters, phones, profile, emptyFlow(), query)
        .onEach { states += it }

    @Test
    fun letterJumpsIncludeOnlyLoadedSections() {
        val list = ContactsUiState(
            loading = false,
            sections = listOf(ContactSection("A", listOf(ada)), ContactSection("G", listOf(grace))),
        )
        assertEquals(1, list.sectionIndex("A"))
        assertEquals(3, list.sectionIndex("G"))
        val full = list.copy(profileLoaded = true, favourites = listOf(ada), frequent = listOf(grace))
        assertEquals(10, full.sectionIndex("G"))
    }

    @Test
    fun namesWaitOnlyForVisibilityAndHiddenContactsStayOutOfSearch() = runTest {
        list.launchIn(backgroundScope)
        runCurrent()
        assertTrue(states.isEmpty())
        filters.emit(ContactSettings() to setOf(ada.id))
        runCurrent()
        val first = states.single()
        assertFalse(first.loading)
        assertFalse(first.profileLoaded)
        assertEquals(listOf(grace.id), first.visibleIds)
        assertTrue(first.favourites.isEmpty())
        query.value = "Ada"
        runCurrent()
        assertTrue(states.last().results.isEmpty())
        profile.emit(null)
        runCurrent()
        assertTrue(states.last().profileLoaded)
    }

    @Test
    fun delayedPhonesCompleteNumberSearchAndClearingReusesSections() = runTest {
        list.launchIn(backgroundScope)
        runCurrent()
        filters.emit(ContactSettings(sortByFamilyName = true) to emptySet())
        runCurrent()
        val first = states.single()
        assertEquals(listOf(grace.id, ada.id), first.visibleIds)
        query.value = "Ada"
        runCurrent()
        assertEquals(listOf(ada.id), states.last().visibleIds)
        query.value = "555"
        runCurrent()
        assertTrue(states.last().loading)
        phones.emit(listOf(ContactPhone(2, "555 1234", "5551234")))
        runCurrent()
        assertFalse(states.last().loading)
        assertEquals(listOf(grace.id), states.last().visibleIds)
        query.value = ""
        runCurrent()
        assertSame(first.sections, states.last().sections)
        assertEquals("555 1234", states.last().numbers[grace.id])
    }
}
