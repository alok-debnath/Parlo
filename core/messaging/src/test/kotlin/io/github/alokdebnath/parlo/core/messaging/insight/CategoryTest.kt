package io.github.alokdebnath.parlo.core.messaging.insight

import io.github.alokdebnath.parlo.core.messaging.insight.MessageCategory.OneTimeCode
import io.github.alokdebnath.parlo.core.messaging.insight.MessageCategory.Personal
import io.github.alokdebnath.parlo.core.messaging.insight.MessageCategory.Promotion
import io.github.alokdebnath.parlo.core.messaging.insight.MessageCategory.Transaction
import io.github.alokdebnath.parlo.core.messaging.insight.MessageCategory.Update
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryTest {
    private fun cat(address: String, body: String, contact: Boolean = false) = categorize(address, body, contact)

    @Test
    fun `contacts and phone numbers are personal`() {
        assertEquals(Personal, cat("+919876543210", "Call me at 9876543210", contact = true))
        assertEquals(Personal, cat("+919876543210", "My code is 123456", contact = true))
        assertEquals(Personal, cat("+919876543210", "Call me at 9876543210"))
        assertEquals(Personal, cat("+14155550123", "Dinner at 7? I paid Rs 500 last time"))
    }

    @Test
    fun `a code from a phone number that is not a contact is a one time code`() {
        assertEquals(OneTimeCode, cat("+14155550123", "Your verification code is 482913"))
    }

    @Test
    fun `promotional dlt ids are promotion even with a code`() {
        assertEquals(Promotion, cat("JD-AMAZON-P", "Big sale! Up to 70% off"))
        assertEquals(Promotion, cat("VM-HDFCBK-P", "123456 is your OTP"))
    }

    @Test
    fun `business messages`() {
        assertEquals(OneTimeCode, cat("AX-HDFCBK", "123456 is your OTP for login. Do not share"))
        assertEquals(OneTimeCode, cat("Google", "G-123456 is your Google verification code."))
        assertEquals(Transaction, cat("AX-HDFCBK-T", "Rs.500.00 debited from A/c XX1234 on 12-12-25"))
        assertEquals(Transaction, cat("HDFCBK", "Sent Rs.500.00 From HDFC Bank A/C *1234 To ZOMATO On 12/12/25"))
        assertEquals(Transaction, cat("CHASE", "Card ending in 1234 purchase of \$12.30 at AMAZON.COM"))
        assertEquals(Transaction, cat("VM-SBIINB-T", "Your txn at SHOP was successful. A/c debited"))
        assertEquals(Update, cat("VM-SBIINB-T", "Your statement is ready, download from the app"))
        assertEquals(Update, cat("VM-HDFCBK-S", "Your KYC is updated. Thank you"))
        assertEquals(Update, cat("CP-UIDAI-G", "Your Aadhaar update request is processed"))
        assertEquals(Update, cat("AMAZON", "Your order has shipped and will arrive tomorrow"))
        assertEquals(Update, cat("VM-HDFCBK-S", "Win a prize"))
    }

    @Test
    fun `reminders under a transactional id are updates`() {
        assertEquals(Update, cat("VM-HDFCBK-T", "Rs 799.00 will be debited from your a/c on 15-Dec"))
    }

    @Test
    fun `plain ids use marketing words`() {
        assertEquals(Promotion, cat("ZOMATO", "Flat 50 off on your next order. Click here"))
        assertEquals(Promotion, cat("Shopify", "Spring deals are live. Reply STOP to opt out"))
        assertEquals(Promotion, cat("57575", "Limited time: 20% off everything. Text STOP to end"))
        assertEquals(Update, cat("57575", "Your table is ready"))
    }
}
