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
    fun typedDigitsMapOntoTheFormattedNumber() {
        assertEquals(listOf(4..7), digitRangesIn("98765 43210", 4..6))
        assertEquals(listOf(0..4), digitRangesIn("98765 43210", 0..4))
        assertEquals(emptyList<IntRange>(), digitRangesIn("98765 43210", null))
        assertEquals(emptyList<IntRange>(), digitRangesIn("98765 43210", 20..22))
    }
}
