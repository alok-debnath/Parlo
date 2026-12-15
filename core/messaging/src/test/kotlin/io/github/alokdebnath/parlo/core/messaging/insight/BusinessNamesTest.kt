package io.github.alokdebnath.parlo.core.messaging.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BusinessNamesTest {
    @Test
    fun `known headers resolve`() {
        val cases = mapOf(
            "HDFCBK" to "HDFC Bank", "SBIINB" to "SBI", "SBIUPI" to "SBI", "AXISBK" to "Axis Bank",
            "KOTAKB" to "Kotak Bank",
            "PAYTMB" to "Paytm", "JIOPAY" to "Jio", "AIRTEL" to "Airtel", "AMAZON" to "Amazon", "AMZNIN" to "Amazon",
            "FLPKRT" to "Flipkart", "SWIGGY" to "Swiggy", "ZOMATO" to "Zomato", "IRCTCI" to "IRCTC",
            "UIDAI" to "UIDAI (Aadhaar)",
            "GOOGLE" to "Google", "APPLE" to "Apple", "PAYPAL" to "PayPal", "MPESA" to "M-Pesa", "HSBC" to "HSBC",
            "WELLSFARGO" to "Wells Fargo", "REVOLUT" to "Revolut",
        )
        cases.forEach { (header, name) -> assertEquals(header, name, businessName(header)) }
    }

    @Test
    fun `case and punctuation are ignored`() {
        assertEquals("IRCTC", businessName("IRCTCi"))
        assertEquals("M-Pesa", businessName("M-PESA"))
        assertEquals("HDFC Bank", businessName("hdfcbk"))
    }

    @Test
    fun `variants fall back to the first five or six characters`() {
        assertEquals("ICICI Bank", businessName("ICICIX"))
        assertEquals("Paytm", businessName("PAYTMX"))
        assertEquals("Airtel", businessName("AIRTELPAY"))
    }

    @Test
    fun `unknown header is null`() {
        assertNull(businessName("QWXZYV"))
        assertNull(businessName(""))
    }
}
