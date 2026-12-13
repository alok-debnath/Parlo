package io.github.alokdebnath.parlo.core.telecom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsAppTest {
    @Test
    fun nationalNumberGetsTheCountryCode() {
        assertEquals("919876543210", WhatsApp.chatNumber("98765 43210", "IN"))
        assertEquals("14155552671", WhatsApp.chatNumber("(415) 555-2671", "US"))
    }

    @Test
    fun internationalFormsAreNormalised() {
        assertEquals("919876543210", WhatsApp.chatNumber("+91 98765-43210", "US"))
        assertEquals("919876543210", WhatsApp.chatNumber("00919876543210", "GB"))
        assertEquals("919876543210", WhatsApp.chatNumber("00919876543210", "US"))
        assertEquals("447911123456", WhatsApp.chatNumber("07911 123456", "GB"))
    }

    @Test
    fun numbersWithNoChatAreRejected() {
        assertNull(WhatsApp.chatNumber("", "IN"))
        assertNull(WhatsApp.chatNumber("   ", "IN"))
        assertNull(WhatsApp.chatNumber("100", "IN"))
        assertNull(WhatsApp.chatNumber("112", "US"))
        assertNull(WhatsApp.chatNumber("*#06#", "US"))
        assertNull(WhatsApp.chatNumber("98765,43210", "IN"))
        assertNull(WhatsApp.chatNumber("Private number", "US"))
        assertNull(WhatsApp.chatNumber("-1", "US"))
        assertNull(WhatsApp.chatNumber("12345", "IN"))
    }
}
