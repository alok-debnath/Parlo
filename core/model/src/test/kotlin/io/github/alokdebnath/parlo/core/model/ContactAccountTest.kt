package io.github.alokdebnath.parlo.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ContactAccountTest {
    private val google = ContactAccount("me@example.com", "com.google", "me@example.com")
    private val accounts = listOf(ContactAccount.Device, google)

    @Test
    fun nothingRememberedSavesToThePhone() {
        assertEquals(ContactAccount.Device, ContactAccount.saveTarget(null, accounts))
    }

    @Test
    fun aRememberedAccountIsUsed() {
        assertEquals(google, ContactAccount.saveTarget(google, accounts))
    }

    @Test
    fun aChangedLabelStillMatches() {
        assertEquals(google, ContactAccount.saveTarget(google.copy(label = "Work"), accounts))
    }

    @Test
    fun aRemovedAccountFallsBackToThePhone() {
        val gone = ContactAccount("old@example.com", "com.google", "old@example.com")
        assertEquals(ContactAccount.Device, ContactAccount.saveTarget(gone, accounts))
    }
}
