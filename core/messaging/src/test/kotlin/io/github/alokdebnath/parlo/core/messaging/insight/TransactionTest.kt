@file:Suppress("ktlint:standard:max-line-length")

package io.github.alokdebnath.parlo.core.messaging.insight

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TransactionTest {
    private fun tx(body: String) = requireNotNull(parseTransaction(body)) { "no transaction in: $body" }

    private fun check(
        body: String,
        amount: String,
        currency: String?,
        direction: TransactionDirection,
        tail: String? = null,
        party: String? = null,
        balance: String? = null,
        ref: String? = null,
    ) {
        val t = tx(body)
        assertEquals(body, BigDecimal(amount), t.amount)
        assertEquals(body, currency, t.currency)
        assertEquals(body, direction, t.direction)
        assertEquals(body, tail, t.accountTail)
        assertEquals(body, party, t.counterparty)
        assertEquals(body, balance?.let(::BigDecimal), t.availableBalance)
        assertEquals(body, ref, t.reference)
    }

    @Test
    fun `hdfc upi debit and credit`() {
        check(
            "Sent Rs.500.00 From HDFC Bank A/C *1234 To ZOMATO On 12/12/25 Ref 412345678901 Not You? Call 18002586161",
            "500.00",
            "INR",
            TransactionDirection.Debit,
            "1234",
            "ZOMATO",
            ref = "412345678901",
        )
        check(
            "Rs. 1,250.00 credited to a/c **1234 on 12-12-25 by VPA ravi.k@okaxis (UPI Ref No 412345678902)",
            "1250.00",
            "INR",
            TransactionDirection.Credit,
            "1234",
            "ravi.k@okaxis",
            ref = "412345678902",
        )
    }

    @Test
    fun `sbi debit and credit`() {
        check(
            "Dear UPI user A/C X1234 debited by 500.0 on date 12Dec25 trf to RAMESH KUMAR Refno 412345678903. If not u? call 1800111109",
            "500.0",
            null,
            TransactionDirection.Debit,
            "1234",
            "RAMESH KUMAR",
            ref = "412345678903",
        )
        check(
            "Your A/C XXXXX123456 Credited INR 1,00,000.00 on 12/12/25 -Deposit. Avl Bal INR 1,25,000.50. -SBI",
            "100000.00",
            "INR",
            TransactionDirection.Credit,
            "3456",
            balance = "125000.50",
        )
    }

    @Test
    fun `icici debit credit and card spend`() {
        check(
            "ICICI Bank Acct XX123 debited for Rs 2,300.00 on 12-Dec-25; JOHN credited. UPI:412345678904. Call 18002662 for dispute.",
            "2300.00",
            "INR",
            TransactionDirection.Debit,
            "123",
            ref = "412345678904",
        )
        check(
            "Dear Customer, Acct XX123 is credited with Rs 1,000.00 on 12-Dec-25 from JOHN DOE. UPI:412345678905",
            "1000.00",
            "INR",
            TransactionDirection.Credit,
            "123",
            "JOHN DOE",
            ref = "412345678905",
        )
        check(
            "Rs 1,200.00 spent on ICICI Bank Card XX1234 on 12-Dec-25 at AMAZON. Avl Limit: Rs 50,000.00",
            "1200.00",
            "INR",
            TransactionDirection.Debit,
            "1234",
            "AMAZON",
        )
    }

    @Test
    fun `axis kotak and wallets`() {
        check(
            "Rs 500 debited from A/c no. XX1234 on 12-12-25 14:22:01 (IST) UPI/P2M/412345678906/ZOMATO\nNot you? SMS BLOCK UPI to 919951860002",
            "500",
            "INR",
            TransactionDirection.Debit,
            "1234",
            "ZOMATO",
            ref = "412345678906",
        )
        check(
            "Sent Rs.250.00 from Kotak Bank AC X1234 to sunil@ybl on 12-12-25.UPI Ref 412345678907.",
            "250.00",
            "INR",
            TransactionDirection.Debit,
            "1234",
            "sunil@ybl",
            ref = "412345678907",
        )
        check(
            "Paid ₹200 to Swiggy. UPI Ref 412345678908. Avl Bal: ₹1,400.50",
            "200",
            "INR",
            TransactionDirection.Debit,
            party = "Swiggy",
            balance = "1400.50",
            ref = "412345678908",
        )
        check("Received ₹500 from John Doe on PhonePe", "500", "INR", TransactionDirection.Credit, party = "John Doe")
        check(
            "Paid Rs.89 to Zomato from Paytm Balance. Updated Balance: Rs 311.00",
            "89",
            "INR",
            TransactionDirection.Debit,
            party = "Zomato",
            balance = "311.00",
        )
        check("Rs 10 cashback received in your Paytm wallet", "10", "INR", TransactionDirection.Credit)
        check(
            "Refund of Rs 799.00 credited to your a/c XX4321 for order 55",
            "799.00",
            "INR",
            TransactionDirection.Credit,
            "4321",
        )
        check(
            "Money Sent! INR 1,500 from HDFC Bank card ending 9876 at Uber India on 12-12-25",
            "1500",
            "INR",
            TransactionDirection.Debit,
            "9876",
            "Uber India",
        )
    }

    @Test
    fun `us and uk bank and wallet messages`() {
        check(
            "Wells Fargo: A \$25.00 transaction was made on your debit card ending in 1234 at STARBUCKS on 12/12.",
            "25.00",
            "USD",
            TransactionDirection.Debit,
            "1234",
            "STARBUCKS",
        )
        check(
            "Chase: Card ending in 1234 purchase of \$12.30 at AMAZON.COM",
            "12.30",
            "USD",
            TransactionDirection.Debit,
            "1234",
            "AMAZON",
        )
        check(
            "BofA: Card ending in 5678 was charged \$45.10 at SHELL OIL. Avail bal \$1,204.33",
            "45.10",
            "USD",
            TransactionDirection.Debit,
            "5678",
            "SHELL OIL",
            balance = "1204.33",
        )
        check("Venmo: John Doe paid you \$25.00", "25.00", "USD", TransactionDirection.Credit, party = "John Doe")
        check("You paid Sam Lee \$18.50 on Venmo", "18.50", "USD", TransactionDirection.Debit, party = "Sam Lee")
        check(
            "PayPal: You sent \$20.00 USD to Maria Garcia",
            "20.00",
            "USD",
            TransactionDirection.Debit,
            party = "Maria Garcia",
        )
        check("Cash App: You received \$5 from \$cashtag", "5", "USD", TransactionDirection.Credit)
        check(
            "Revolut: You paid £4.50 at Pret A Manger on 12 Dec",
            "4.50",
            "GBP",
            TransactionDirection.Debit,
            party = "Pret A Manger",
        )
        check(
            "Barclays: A payment of £120.00 to LANDLORD LTD was made from acct ...4321",
            "120.00",
            "GBP",
            TransactionDirection.Debit,
            "4321",
            "LANDLORD LTD",
        )
        check(
            "Wise: You sent 100.00 EUR to Anna Schmidt",
            "100.00",
            "EUR",
            TransactionDirection.Debit,
            party = "Anna Schmidt",
        )
        check(
            "Card payment of 1.234,56 EUR at MERCADONA, card ending 4455",
            "1234.56",
            "EUR",
            TransactionDirection.Debit,
            "4455",
            "MERCADONA",
        )
    }

    @Test
    fun `m-pesa`() {
        check(
            "QK12ABC4DE Confirmed. Ksh500.00 sent to JOHN DOE 0712345678 on 12/12/25 at 2:30 PM. New M-PESA balance is Ksh1,234.00. Transaction cost, Ksh7.00.",
            "500.00",
            "KES",
            TransactionDirection.Debit,
            party = "JOHN DOE",
            balance = "1234.00",
            ref = "QK12ABC4DE",
        )
        check(
            "QK12ABC4DF Confirmed. You have received Ksh1,500.00 from MARY WANJIKU 0722000000 on 12/12/25. New M-PESA balance is Ksh2,734.00.",
            "1500.00",
            "KES",
            TransactionDirection.Credit,
            party = "MARY WANJIKU",
            balance = "2734.00",
            ref = "QK12ABC4DF",
        )
    }

    @Test
    fun `not transactions`() {
        val bodies = listOf(
            "123456 is your OTP. OTP for txn of Rs 500 at AMAZON. Do not share.",
            "Get Rs 500 cashback on your first UPI payment. T&C apply",
            "Win up to Rs 10,000 cashback! Offer valid till 31 Dec",
            "Flat \$10 cashback offer on your next purchase",
            "Your bill of Rs 1,234.00 is due on 15-Dec. Pay now to avoid late fee",
            "Rs 799.00 will be debited from your a/c XX1234 on 15-Dec for Netflix",
            "Reminder: your card payment of \$120.00 is due on 20 Dec",
            "UPI txn of Rs 500 failed. If debited, amount will be refunded",
            "Ravi has requested Rs 500 from you. Approve on PhonePe",
            "Hi, you are pre-approved for a loan of Rs 5,00,000",
            "Call me at 9876543210 or pay Rs 500 later",
            "Dinner was 25 bucks, I paid",
        )
        bodies.forEach { assertNull(it, parseTransaction(it)) }
    }

    @Test
    fun `balance and limit amounts are never the amount`() {
        val t = tx("Avl Bal Rs 9,000.00. Rs 150.00 debited from a/c XX1234 at CAFE")
        assertEquals(BigDecimal("150.00"), t.amount)
        assertEquals(BigDecimal("9000.00"), t.availableBalance)
        assertNotNull(tx("Spent Rs 99 on card XX1234 at SHOP. Avl Lmt Rs 2,00,000").counterparty)
        assertEquals(BigDecimal("99"), tx("Avl Lmt Rs 2,00,000. Spent Rs 99 on card XX1234 at SHOP").amount)
    }
}
