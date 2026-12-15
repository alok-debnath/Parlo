@file:Suppress("ktlint:standard:max-line-length")

package io.github.alokdebnath.parlo.core.messaging.insight

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthSpendTest {
    private fun tx(
        amount: String,
        direction: TransactionDirection = TransactionDirection.Debit,
        party: String? = null,
        currency: String? = "INR",
        tail: String? = "1234",
        ref: String? = null,
    ) = Transaction(BigDecimal(amount), currency, direction, tail, party, null, ref)

    private fun day(month: Int, day: Int, year: Int = 2026) = LocalDate.of(year, month, day)

    @Test
    fun `empty input gives no months`() {
        assertTrue(summarize(emptyList()).isEmpty())
    }

    @Test
    fun `groups by month newest first and splits spent and received`() {
        val result = summarize(
            listOf(
                day(11, 3) to tx("100", party = "Swiggy", ref = "a"),
                day(12, 2) to tx("250.50", party = "Zomato", ref = "b"),
                day(12, 9) to tx("1000", TransactionDirection.Credit, party = "Ravi", ref = "c"),
                day(12, 20) to tx("49.50", party = "Zomato", ref = "d"),
                day(1, 5, 2027) to tx("10", ref = "e"),
            ),
        )
        assertEquals(
            listOf(YearMonth.of(2027, 1), YearMonth.of(2026, 12), YearMonth.of(2026, 11)),
            result.map {
                it.month
            },
        )
        val december = result[1]
        assertEquals(BigDecimal("300.00"), december.spent)
        assertEquals(BigDecimal("1000"), december.received)
        assertEquals(3, december.count)
        assertEquals(listOf("Zomato" to BigDecimal("300.00")), december.topCounterparties)
    }

    @Test
    fun `currencies are never mixed`() {
        val result = summarize(
            listOf(
                day(12, 2) to tx("100", currency = "INR", ref = "a"),
                day(12, 3) to tx("20", currency = "USD", ref = "b"),
                day(12, 4) to tx("5", currency = null, ref = "c"),
            ),
        )
        assertEquals(listOf("INR", "USD", null), result.map { it.currency })
        assertEquals(listOf(BigDecimal("100"), BigDecimal("20"), BigDecimal("5")), result.map { it.spent })
    }

    @Test
    fun `top counterparties are the five biggest ignoring case`() {
        val parties = listOf("A" to "10", "B" to "60", "C" to "50", "D" to "40", "E" to "30", "F" to "20", "b" to "5")
        val result = summarize(
            parties.mapIndexed { i, (name, amount) ->
                day(12, i + 1) to
                    tx(amount, party = name, ref = "r$i")
            },
        )
        assertEquals(
            listOf(
                "B" to BigDecimal("65"),
                "C" to BigDecimal("50"),
                "D" to BigDecimal("40"),
                "E" to BigDecimal("30"),
                "F" to BigDecimal("20"),
            ),
            result.single().topCounterparties,
        )
    }

    @Test
    fun `credits and unnamed payments stay out of the top list`() {
        val result = summarize(
            listOf(
                day(12, 1) to tx("500", TransactionDirection.Credit, party = "Ravi", ref = "a"),
                day(12, 2) to tx("70", ref = "b"),
            ),
        )
        assertTrue(result.single().topCounterparties.isEmpty())
    }

    @Test
    fun `the same payment reported twice counts once`() {
        val bank = tx("500.00", party = "ZOMATO", ref = "412345678901")
        val again = tx("500", party = "Zomato", ref = "412345678901")
        val result = summarize(listOf(day(12, 2) to bank, day(12, 2) to again))
        assertEquals(1, result.single().count)
        assertEquals(BigDecimal("500.00"), result.single().spent)
    }

    @Test
    fun `different references or days are different payments`() {
        val result = summarize(
            listOf(
                day(12, 2) to tx("500", ref = "1"),
                day(12, 2) to tx("500", ref = "2"),
                day(12, 3) to tx("500", ref = "1"),
                day(12, 3) to tx("500", ref = "1", tail = "9999"),
                day(12, 3) to tx("500", TransactionDirection.Credit, ref = "1"),
            ),
        )
        assertEquals(5, result.single().count)
    }

    @Test
    fun `timed variant merges lookalikes within two minutes`() {
        fun at(h: Int, m: Int, s: Int = 0) = LocalDateTime.of(2026, 12, 2, h, m, s)
        val result = summarizeAt(
            listOf(
                at(14, 22, 5) to tx("500", party = "ZOMATO", tail = "1234", ref = "1"),
                at(14, 22, 40) to tx("500", party = "Zomato", tail = null, ref = null),
                at(14, 30) to tx("500", party = "ZOMATO", ref = "2"),
                at(14, 31) to tx("120", party = "Uber", ref = "3"),
            ),
        )
        assertEquals(3, result.single().count)
        assertEquals(BigDecimal("1120"), result.single().spent)
    }

    @Test
    fun `timed variant sorts its input and honours the window edge`() {
        fun at(m: Int, s: Int = 0) = LocalDateTime.of(2026, 12, 2, 10, m, s)
        val result = summarizeAt(
            listOf(
                at(4, 30) to tx("90", ref = "b"),
                at(3, 0) to tx("90", ref = "a"),
            ),
        )
        assertEquals(1, result.single().count)
        val apart = summarizeAt(listOf(at(0, 0) to tx("90", ref = "a"), at(2, 0) to tx("90", ref = "b")))
        assertEquals(2, apart.single().count)
    }

    @Test
    fun `works with parsed messages`() {
        val debit = parseTransaction("Paid ₹200 to Swiggy. UPI Ref 412345678908. Avl Bal: ₹1,400.50")!!
        val credit = parseTransaction("Received ₹500 from John Doe on PhonePe")!!
        val result = summarize(listOf(day(12, 2) to debit, day(12, 3) to credit, day(12, 2) to debit))
        assertEquals(BigDecimal("200"), result.single().spent)
        assertEquals(BigDecimal("500"), result.single().received)
        assertEquals(listOf("Swiggy" to BigDecimal("200")), result.single().topCounterparties)
    }
}
