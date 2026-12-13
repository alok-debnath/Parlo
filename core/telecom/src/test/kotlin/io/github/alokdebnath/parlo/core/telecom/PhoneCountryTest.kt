package io.github.alokdebnath.parlo.core.telecom

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneCountryTest {
    @Test
    fun countryPrefersTheFirstNonBlankSource() {
        assertEquals("IN", pickCountry("in", "us", "gb"))
        assertEquals("US", pickCountry("", null, "us"))
        assertEquals("GB", pickCountry(null, " ", "GB"))
        assertEquals("US", pickCountry(null, "", ""))
    }
}
