@file:Suppress("ktlint:standard:max-line-length")

package io.github.alokdebnath.parlo.core.messaging.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamTest {
    private val phone = "+919812345678"

    private fun verdict(body: String, address: String = phone, contact: Boolean = false) =
        spamVerdict(address, body, contact)

    @Test
    fun `scam texts from phone numbers are likely spam`() {
        val cases = mapOf(
            "Dear customer your SBI KYC is expired. Update immediately: http://sbi-kyc.xyz/u" to
                SpamReason.KycOrAccountThreat,
            "Your PAN update is pending, account will be blocked today" to SpamReason.KycOrAccountThreat,
            "Dear consumer, electricity will be disconnected tonight 9:30 PM. Call 9000012345" to
                SpamReason.UtilityDisconnection,
            "Congratulations! You have won Rs 25,00,000 in lucky draw" to SpamReason.PrizeOrLottery,
            "Instant loan approved! Get Rs 50000 in 5 minutes" to SpamReason.LoanOffer,
            "Work from home. Earn Rs 5000 per day. Join now" to SpamReason.JobOrEasyMoney,
            "Part time job: like videos and earn daily income" to SpamReason.JobOrEasyMoney,
            "Invest in crypto and double your money in 7 days" to SpamReason.InvestmentScam,
            "USPS: your parcel is held due to an incomplete address. Pay a small fee to redeliver" to
                SpamReason.ParcelFee,
            "Royal Mail: package on hold, pay a redelivery fee" to SpamReason.ParcelFee,
            "You have an unpaid toll balance of \$6.99. Pay now" to SpamReason.UnpaidToll,
            "IRS: you are eligible for a tax refund of \$1,402. Claim here" to SpamReason.TaxRefund,
            "HMRC: you have a tax refund owed. Verify your details" to SpamReason.TaxRefund,
            "Your Apple ID has been locked. Verify now" to SpamReason.KycOrAccountThreat,
            "Suspicious activity on your account. Call 1-800-555-0100 immediately" to SpamReason.SuspiciousActivityAlert,
            "Hello, I am a lawyer. Your inheritance of 5 million USD awaits" to
                SpamReason.InheritanceOrTransferScam,
            "Install our app http://cdn.example.com/bank.apk to continue" to SpamReason.ApkLink,
        )
        cases.forEach { (body, reason) ->
            val v = verdict(body)
            assertTrue("$body -> $v", v.likelySpam)
            assertTrue(body, reason in v.reasons)
        }
    }

    @Test
    fun `shorteners and odd domains add up`() {
        assertTrue(verdict("Claim your reward now: bit.ly/3xYz click here").likelySpam)
        assertTrue(verdict("Visit pay-fast.top today only", phone).likelySpam)
        assertEquals(listOf(SpamReason.UrlShortener), verdict("see tinyurl.com/abc").reasons)
        assertTrue(SpamReason.SuspiciousDomain in verdict("go to my-bank.click").reasons)
        listOf("cutt.ly", "is.gd", "t.ly", "rb.gy", "shorturl.at").forEach {
            assertTrue(it, SpamReason.UrlShortener in verdict("open $it/abc").reasons)
        }
        listOf("xyz", "top", "click", "live", "shop", "buzz", "icu", "cyou").forEach {
            assertTrue(it, SpamReason.SuspiciousDomain in verdict("visit offers.$it now").reasons)
        }
        assertTrue(SpamReason.WhatsAppMoneyLink in verdict("Earn money daily, chat wa.me/919800000000").reasons)
        assertFalse(SpamReason.WhatsAppMoneyLink in verdict("Chat with me wa.me/919800000000").reasons)
    }

    @Test
    fun `asking for secrets is flagged but warning against sharing is not`() {
        assertTrue(SpamReason.AsksForSecret in verdict("Please share your OTP to verify").reasons)
        assertTrue(SpamReason.AsksForSecret in verdict("Reply with your CVV to confirm").reasons)
        assertFalse(SpamReason.AsksForSecret in verdict("Never share your OTP with anyone").reasons)
        assertFalse(SpamReason.AsksForSecret in verdict("Do not share OTP, PIN or CVV").reasons)
        assertFalse(SpamReason.AsksForSecret in verdict("Please don't share your PIN").reasons)
    }

    @Test
    fun `wrong number openers alone are suspicious but not enough`() {
        val v = verdict("Hi, is this Mark?", "+447700900123")
        assertEquals(listOf(SpamReason.WrongNumberOpener), v.reasons)
        assertFalse(v.likelySpam)
        assertTrue(
            verdict(
                "Sorry wrong number. Anyway, I made good money from crypto, want to learn?",
                "+447700900123",
            ).likelySpam,
        )
    }

    @Test
    fun `contacts are never spam`() {
        val v = verdict("You have won the lottery! bit.ly/x share your OTP now", contact = true)
        assertEquals(SpamVerdict(0, emptyList()), v)
    }

    @Test
    fun `legitimate dlt senders are not spam`() {
        assertFalse(
            verdict("Dear customer, complete your KYC update by 31 Dec. Visit branch.", "VM-HDFCBK-S").likelySpam,
        )
        val v = verdict("Dear customer your KYC is pending, update at https://hdfcbank.com/kyc", "VM-HDFCBK-S")
        assertTrue(SpamReason.TrustedBusinessSender in v.reasons)
        assertFalse(v.likelySpam)
        assertFalse(verdict("Rs.500.00 debited from A/c XX1234. Never share OTP or PIN.", "AX-SBIINB-T").likelySpam)
        assertEquals(
            0,
            verdict("CoWIN: your vaccination is scheduled, immediately visit the centre", "CP-COWIN-G").score,
        )
    }

    @Test
    fun `ordinary messages score zero`() {
        listOf(
            "Call me at 9876543210",
            "Running late, see you at 8",
            "Your OTP is 123456. Do not share it with anyone.",
            "Rs 500 debited from A/c XX1234 at AMAZON",
            "Your package was delivered to the front desk",
            "Your Uber code: 1234",
        ).forEach { assertFalse(it, verdict(it).likelySpam) }
        assertEquals(0, verdict("Running late, see you at 8").score)
    }

    @Test
    fun `plain links and urgency are weak signals`() {
        val v = verdict("Check https://example.com/ today only")
        assertFalse(v.likelySpam)
        assertTrue(v.score > 0)
    }

    @Test
    fun `score stays between 0 and 100`() {
        val v =
            verdict(
                "You won the lottery! Share your OTP, click here bit.ly/x work from home earn Rs 5000 per day immediately kyc update .apk",
            )
        assertEquals(100, v.score)
    }
}
