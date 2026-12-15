@file:Suppress("ktlint:standard:max-line-length")

package io.github.alokdebnath.parlo.core.messaging.insight

import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DueTest {
    private val received = LocalDate.of(2026, 12, 15)

    private fun due(body: String, at: LocalDate = received) = requireNotNull(parseDue(body, at)) { "no due in: $body" }

    private fun check(
        body: String,
        kind: DueKind,
        amount: String?,
        currency: String?,
        date: LocalDate,
        at: LocalDate = received,
    ) {
        val d = due(body, at)
        assertEquals(body, Due(kind, amount?.let(::BigDecimal), currency, date), d)
    }

    @Test
    fun `electricity gas water and broadband bills`() {
        check(
            "Dear Customer, your BSES electricity bill of Rs 1,845.00 is due on 18-12-2026. Pay now to avoid disconnection.",
            DueKind.Bill,
            "1845.00",
            "INR",
            LocalDate.of(2026, 12, 18),
        )
        check(
            "Indraprastha Gas: Your gas bill Rs.560 for Nov is due by 22/12/2026.",
            DueKind.Bill,
            "560",
            "INR",
            LocalDate.of(2026, 12, 22),
        )
        check(
            "Your water bill of Rs 340.50 is due date: 20 Dec 2026",
            DueKind.Bill,
            "340.50",
            "INR",
            LocalDate.of(2026, 12, 20),
        )
        check(
            "ACT Fibernet: broadband bill Rs 1,179 due on 2026-12-28. Pay via app.",
            DueKind.Bill,
            "1179",
            "INR",
            LocalDate.of(2026, 12, 28),
        )
        check(
            "Your Airtel postpaid bill of Rs 799 is due by 18/12",
            DueKind.Bill,
            "799",
            "INR",
            LocalDate.of(2026, 12, 18),
        )
        check(
            "Con Edison: your bill of \$112.40 is due Jan 5. Pay online.",
            DueKind.Bill,
            "112.40",
            "USD",
            LocalDate.of(2027, 1, 5),
        )
        check(
            "Octopus Energy: your gas bill of £86.20 is due on 2027-01-03",
            DueKind.Bill,
            "86.20",
            "GBP",
            LocalDate.of(2027, 1, 3),
        )
    }

    @Test
    fun `credit card prefers the total due`() {
        check(
            "HDFC Bank Credit Card XX1234: Total amount due Rs 15,230.50, Minimum amount due Rs 761.00. Pay by 05/01/2027",
            DueKind.CardPayment,
            "15230.50",
            "INR",
            LocalDate.of(2027, 1, 5),
        )
        check(
            "SBI Card: Minimum amount due Rs 500.00, Total due Rs 9,800.00 due date: 8-Jan-27",
            DueKind.CardPayment,
            "9800.00",
            "INR",
            LocalDate.of(2027, 1, 8),
        )
        check(
            "Barclaycard: your minimum payment of £25.00 is due by 3 Jan 2027",
            DueKind.CardPayment,
            "25.00",
            "GBP",
            LocalDate.of(2027, 1, 3),
        )
        check(
            "Your credit card statement is ready. Minimum amount due Rs 750 due on 12/01/2027",
            DueKind.CardPayment,
            "750",
            "INR",
            LocalDate.of(2027, 1, 12),
        )
    }

    @Test
    fun `emi`() {
        check(
            "EMI of Rs 12,500 for your loan A/c XX4455 will be auto-debited on 5th. Maintain sufficient balance.",
            DueKind.Emi,
            "12500",
            "INR",
            LocalDate.of(2027, 1, 5),
        )
        check(
            "Your loan instalment of Rs 8,200 is due on 10-01-2027. Pay before due date.",
            DueKind.Emi,
            "8200",
            "INR",
            LocalDate.of(2027, 1, 10),
        )
    }

    @Test
    fun `recharge expiry`() {
        check(
            "Your Jio prepaid plan expires on 20-Dec-26. Recharge now to keep enjoying services.",
            DueKind.Recharge,
            null,
            null,
            LocalDate.of(2026, 12, 20),
        )
        check(
            "Airtel: your pack validity ends soon. Recharge with Rs 299 before 19/12.",
            DueKind.Recharge,
            "299",
            "INR",
            LocalDate.of(2026, 12, 19),
        )
    }

    @Test
    fun `subscriptions`() {
        check(
            "Netflix: your subscription renews on Dec 28. \$15.49 will be charged to your card.",
            DueKind.Subscription,
            "15.49",
            "USD",
            LocalDate.of(2026, 12, 28),
        )
        check(
            "Spotify Premium renews on 28 December 2026 for €10.99",
            DueKind.Subscription,
            "10.99",
            "EUR",
            LocalDate.of(2026, 12, 28),
        )
        check(
            "Your Hotstar subscription valid till 31/12/2026. Renew to continue.",
            DueKind.Subscription,
            null,
            null,
            LocalDate.of(2026, 12, 31),
        )
    }

    @Test
    fun `other expiries`() {
        check(
            "Your insurance premium payment is due on 2026-12-30",
            DueKind.Subscription,
            null,
            null,
            LocalDate.of(2026, 12, 30),
        )
        check(
            "Your KYC document expires on 31 Dec 2026. Update to avoid payment limits.",
            DueKind.Other,
            null,
            null,
            LocalDate.of(2026, 12, 31),
        )
    }

    @Test
    fun `year is inferred and rolls over after thirty days`() {
        val body = "Your bill of Rs 500 is due on "
        assertEquals(LocalDate.of(2027, 1, 10), due(body + "10/01").dueDate)
        assertEquals(LocalDate.of(2026, 12, 20), due(body + "20/12").dueDate)
        assertEquals(LocalDate.of(2026, 11, 20), due(body + "20/11").dueDate)
        assertEquals(LocalDate.of(2027, 11, 1), due(body + "01/11").dueDate)
        assertEquals(LocalDate.of(2027, 2, 3), due("Bill due by Feb 3", LocalDate.of(2026, 12, 15)).dueDate)
        assertEquals(LocalDate.of(2026, 2, 3), due("Bill due by Feb 3", LocalDate.of(2026, 1, 20)).dueDate)
    }

    @Test
    fun `explicit years are kept even in the past`() {
        assertEquals(LocalDate.of(2026, 1, 3), due("Your bill is overdue, it was due on 03-01-2026").dueDate)
    }

    @Test
    fun `a bare day means the next such day`() {
        val body = "Rs 799 will be auto-debited on "
        assertEquals(LocalDate.of(2026, 12, 25), due(body + "25th. Premium plan").dueDate)
        assertEquals(LocalDate.of(2026, 12, 15), due(body + "15th. Premium plan").dueDate)
        assertEquals(LocalDate.of(2027, 1, 5), due(body + "5th. Premium plan").dueDate)
        assertEquals(LocalDate.of(2027, 1, 5), due(body + "5th. Premium plan", LocalDate.of(2026, 12, 31)).dueDate)
    }

    @Test
    fun `day and month order`() {
        assertEquals(LocalDate.of(2026, 12, 18), due("Bill due by 12/18/2026").dueDate)
        assertEquals(LocalDate.of(2026, 12, 18), due("Bill due by 18.12.2026").dueDate)
        assertEquals(LocalDate.of(2027, 3, 4), due("Bill due on 04/03/2027").dueDate)
    }

    @Test
    fun `impossible dates give null`() {
        assertNull(parseDue("Your bill is due on 31/02/2027", received))
        assertNull(parseDue("Your bill is due on 45/13/2027", received))
    }

    @Test
    fun `not dues`() {
        val bodies = listOf(
            "Payment of Rs 1,845.00 received for your electricity bill. Thank you. Next bill due on 18-01-2027",
            "Thank you for your payment of Rs 15,230.50 towards card XX1234. Paid on 12-12-2026",
            "Rs 500 debited from A/c XX1234 at AMAZON. Not due",
            "Get 20% off on recharge. Offer valid till 31/12/2026",
            "Win a free recharge! Offer expires on 20 Dec 2026",
            "123456 is your OTP for bill payment. Valid till 10 mins. Pay by 18/12",
            "Dinner on 18/12? Let me know by tonight",
            "Your package will arrive by 18 Dec",
            "Your bill is due. Please pay soon",
            "Call me at 9876543210",
            "",
        )
        bodies.forEach { assertNull(it, parseDue(it, received)) }
    }
}
