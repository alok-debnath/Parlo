package io.github.alokdebnath.parlo.core.messaging.insight

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrenciesTest {
    private fun money(text: String) = Currencies.findMoney(text).map { it.value.toPlainString() to it.currency }

    @Test
    fun `number styles`() {
        val cases = mapOf(
            "1,234.56" to "1234.56", "1.234,56" to "1234.56", "1,00,000" to "100000", "10,00,000.50" to "1000000.50",
            "12,50" to "12.50", "12.30" to "12.30", "500" to "500", "1.234" to "1234", "0.125" to "0.125",
            "500." to "500",
        )
        cases.forEach { (raw, expected) -> assertEquals(raw, BigDecimal(expected), Currencies.parseAmount(raw)) }
        assertNull(Currencies.parseAmount("."))
    }

    @Test
    fun `symbols and codes map to iso codes`() {
        val cases = mapOf(
            "Rs.500" to ("500" to "INR"), "Rs 1,234.50" to ("1234.50" to "INR"), "INR 500.00" to ("500.00" to "INR"),
            "₹500" to ("500" to "INR"), "$12.30" to ("12.30" to "USD"), "US$5" to ("5" to "USD"),
            "USD 7" to ("7" to "USD"),
            "€9,99" to ("9.99" to "EUR"), "EUR 1.234,56" to ("1234.56" to "EUR"), "£4.50" to ("4.50" to "GBP"),
            "¥1500" to ("1500" to "JPY"), "A$20" to ("20" to "AUD"), "C$20" to ("20" to "CAD"),
            "AED 100" to ("100" to "AED"),
            "Dhs 100" to ("100" to "AED"), "SAR 50" to ("50" to "SAR"), "SGD 8" to ("8" to "SGD"),
            "RM 12.50" to ("12.50" to "MYR"),
            "PHP 300" to ("300" to "PHP"), "₱300" to ("300" to "PHP"), "Rp 50.000" to ("50000" to "IDR"),
            "৳500" to ("500" to "BDT"),
            "PKR 1,000" to ("1000" to "PKR"), "NPR 500" to ("500" to "NPR"), "LKR 500" to ("500" to "LKR"),
            "Ksh500.00" to ("500.00" to "KES"),
            "KES 200" to ("200" to "KES"), "NGN 5,000" to ("5000" to "NGN"), "₦5,000" to ("5000" to "NGN"),
            "ZAR 99" to ("99" to "ZAR"),
            "R$ 25,90" to ("25.90" to "BRL"), "MXN 250" to ("250" to "MXN"), "100 EUR" to ("100" to "EUR"),
            "12.50€" to ("12.50" to "EUR"),
        )
        cases.forEach { (text, expected) -> assertEquals(text, listOf(expected), money(text)) }
    }

    @Test
    fun `a symbol and a trailing code are one amount`() {
        assertEquals(listOf("20.00" to "USD"), money("You sent $20.00 USD to Sam"))
    }

    @Test
    fun `plain numbers and words are not money`() {
        assertEquals(emptyList<Pair<String, String?>>(), money("Call 5551234 at 5 pm, hours 24"))
    }
}
