package io.github.alokdebnath.parlo.feature.dialer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneDisplayTest {
    @Test
    fun pausesWaitsAndCodesAreNotFormatted() {
        assertFalse(isFormattable(""))
        assertFalse(isFormattable("*#06#"))
        assertFalse(isFormattable("123,456"))
        assertFalse(isFormattable("123;456"))
        assertTrue(isFormattable("9876543210"))
        // Not formatted, so the call to the platform formatter is never reached.
        assertEquals("*#06#", formatForDisplay("*#06#", "US"))
    }

    @Test
    fun countryPrefersTheFirstNonBlankSource() {
        assertEquals("IN", pickCountry("in", "us", "gb"))
        assertEquals("US", pickCountry("", null, "us"))
        assertEquals("GB", pickCountry(null, " ", "GB"))
        assertEquals("US", pickCountry(null, "", ""))
    }

    @Test
    fun typedDigitsMapOntoTheFormattedNumber() {
        assertEquals(listOf(4..7), digitRanges("98765 43210", "543"))
        assertEquals(listOf(0..4), digitRanges("98765 43210", "98765"))
        assertEquals(emptyList<IntRange>(), digitRanges("98765 43210", ""))
        assertEquals(emptyList<IntRange>(), digitRanges("98765 43210", "111"))
    }
}
