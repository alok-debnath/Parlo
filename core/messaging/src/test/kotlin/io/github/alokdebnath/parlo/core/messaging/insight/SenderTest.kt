package io.github.alokdebnath.parlo.core.messaging.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SenderTest {
    @Test
    fun `dlt ids split into prefix header and kind`() {
        val cases = mapOf(
            "AX-HDFCBK" to Sender.Business("AX", "HDFCBK", null),
            "VM-HDFCBK-S" to Sender.Business("VM", "HDFCBK", SenderKind.Service),
            "JD-AMAZON-P" to Sender.Business("JD", "AMAZON", SenderKind.Promotional),
            "AD-SBIINB-T" to Sender.Business("AD", "SBIINB", SenderKind.Transactional),
            "CP-UIDAI-G" to Sender.Business("CP", "UIDAI", SenderKind.Government),
            "vm-irctci-t" to Sender.Business("VM", "IRCTCI", SenderKind.Transactional),
        )
        cases.forEach { (address, expected) -> assertEquals(address, expected, parseSender(address)) }
    }

    @Test
    fun `bare headers and suffixed headers have no prefix`() {
        assertEquals(Sender.Business(null, "HDFCBK", null), parseSender("HDFCBK"))
        assertEquals(Sender.Business(null, "HDFCBK", SenderKind.Service), parseSender("HDFCBK-S"))
    }

    @Test
    fun `global alphanumeric ids are businesses without a kind`() {
        listOf("Google", "HSBC", "MPESA", "Amazon", "M-PESA", "Bank Alerts").forEach {
            val sender = parseSender(it)
            assertTrue(it, sender is Sender.Business && sender.kind == null && sender.prefix == null)
        }
        assertEquals("GOOGLE", (parseSender("Google") as Sender.Business).header)
    }

    @Test
    fun `phone numbers`() {
        listOf(
            "+919876543210",
            "+91 98765 43210",
            "98765-43210",
            "+1 (415) 555-0123",
            "+44 7700 900123",
            "02012345678",
        ).forEach {
            assertEquals(it, Sender.Phone(it), parseSender(it))
        }
    }

    @Test
    fun `short codes`() {
        listOf("57575", "32665", "123", "1234567").forEach { assertEquals(it, Sender.ShortCode(it), parseSender(it)) }
    }

    @Test
    fun `whitespace is trimmed`() {
        assertEquals(Sender.ShortCode("57575"), parseSender(" 57575 "))
    }
}
