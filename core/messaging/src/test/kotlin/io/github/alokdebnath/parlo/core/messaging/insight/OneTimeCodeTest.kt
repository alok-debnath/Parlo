package io.github.alokdebnath.parlo.core.messaging.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OneTimeCodeTest {
    @Test
    fun `finds the code in common messages`() {
        val cases = listOf(
            "123456 is your OTP for login to HDFC Bank NetBanking. Do not share with anyone." to "123456",
            "OTP for txn of Rs.1,500.00 at AMAZON on card XX1234 is 482913. Valid for 10 mins." to "482913",
            "Use 7421 as your one time password (OTP) for Swiggy. Never share it." to "7421",
            "Your verification code is 554-321" to "554321",
            "Your verification code is 554 321." to "554321",
            "Dear User, 908172 is the OTP for your SBI account. DO NOT SHARE." to "908172",
            "G-123456 is your Google verification code." to "123456",
            "Your Uber code: 1234. Never share this code." to "1234",
            "<#> 123456 is your Facebook code kj39dKd02Lx" to "123456",
            "Your security code is 99120833" to "99120833",
            "Use 4521 to login. Valid for 5 minutes" to "4521",
            "Tu código de verificación es 482913" to "482913",
            "Seu código é 123456" to "123456",
            "Votre code de vérification est 773201" to "773201",
            "Ihr Bestätigungscode lautet 664512" to "664512",
            "Kode OTP Anda adalah 889900. Jangan berikan kepada siapapun" to "889900",
            "رمز التحقق الخاص بك هو 556677" to "556677",
            "आपका ओटीपी 234567 है" to "234567",
            "आपका कोड 1234 है" to "1234",
            "Passcode: 2468" to "2468",
            "OTP is 2024" to "2024",
        )
        cases.forEach { (body, code) -> assertEquals(body, code, findOneTimeCode(body)) }
    }

    @Test
    fun `labelled codes with letters`() {
        assertEquals("AB12CD", findOneTimeCode("Code: AB12CD"))
        assertEquals("X7K9Q2", findOneTimeCode("Your login code is X7K9Q2. It expires soon."))
        assertNull(findOneTimeCode("Use code: SAVE50 for 50% off"))
        assertNull(findOneTimeCode("Promo code: SAVE50"))
        assertNull(findOneTimeCode("Code: ABCDEF"))
        assertNull(findOneTimeCode("Your code is ready"))
    }

    @Test
    fun `the closest number to the cue wins`() {
        assertEquals("482913", findOneTimeCode("Your OTP is 482913 and valid for 1800 seconds, ref 55667788"))
        assertEquals("112233", findOneTimeCode("Hi 9988 users, your verification code is 112233"))
    }

    @Test
    fun `amounts are not codes`() {
        val bodies = listOf(
            "Your OTP is pending. Paid Rs 5000 at store",
            "Code for Rs. 1500 purchase not generated",
            "OTP: txn of INR 12345 declined",
            "OTP for payment of ₹2500/- on login",
            "Login alert: balance is Rs 1,234.00",
            "Your OTP request for \$1500 failed",
            "Your code for €4500 transfer",
            "Verification of 12345.00 USD pending",
            "Login: amount 12,345.50 debited",
            "OTP service: Rs.99999",
        )
        bodies.forEach { assertNull(it, findOneTimeCode(it)) }
    }

    @Test
    fun `account tails references and ids are not codes`() {
        val bodies = listOf(
            "Login to A/c XX1234 successful",
            "Login on a/c ending 1234 successful",
            "Sign-in for card XXXX5678 was blocked",
            "Authorised on A/c no. 123456",
            "Login ref no 556677 logged",
            "OTP not needed for txn id 99887766",
            "Login activity on acct 4455",
        )
        bodies.forEach { assertNull(it, findOneTimeCode(it)) }
    }

    @Test
    fun `dates times years and phone numbers are not codes`() {
        val bodies = listOf(
            "Login on 12-05-2024 from a new device",
            "Login on 15/12/2026 from Delhi",
            "Login on 12 Dec 2025 from a new device",
            "Login on Dec 12, 2025 from a new device",
            "Login at 10:30 from a new device 4455:12",
            "Your login code expired 1030 hrs",
            "Login help: call 9876543210 now",
            "Login help: call +91 98765 43210 now",
            "Login help: call +91-9876543210 now",
            "Login help: call 1800 123 4567",
            "Login problem? Call (415) 555-0123",
            "Auth call from 01234567890",
        )
        bodies.forEach { assertNull(it, findOneTimeCode(it)) }
    }

    @Test
    fun `messages without a cue or a code give null`() {
        assertNull(findOneTimeCode("See you at 5555 tomorrow"))
        assertNull(findOneTimeCode("Your OTP is sent to your phone"))
        assertNull(findOneTimeCode("Pincode 560001 area"))
        assertNull(findOneTimeCode(""))
    }

    @Test
    fun `isOneTimeCodeMessage follows findOneTimeCode`() {
        assertTrue(isOneTimeCodeMessage("123456 is your OTP"))
        assertFalse(isOneTimeCodeMessage("Hello there"))
    }
}
