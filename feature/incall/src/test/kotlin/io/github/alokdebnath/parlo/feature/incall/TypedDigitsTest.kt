package io.github.alokdebnath.parlo.feature.incall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TypedDigitsTest {
    @Test
    fun keepsWhatWasTypedPerCall() {
        var typed = emptyMap<String, String>()
        "12#".forEach { typed = TypedDigits.type(typed, "a", it) }
        typed = TypedDigits.type(typed, "b", '9')
        assertEquals(mapOf("a" to "12#", "b" to "9"), typed)
    }

    @Test
    fun heldZeroBecomesPlus() {
        val typed = mapOf("a" to "120")
        assertEquals(mapOf("a" to "12+"), TypedDigits.plus(typed, "a"))
    }

    @Test
    fun plusLeavesOtherDigitsAndCallsAlone() {
        val typed = mapOf("a" to "125")
        assertSame(typed, TypedDigits.plus(typed, "a"))
        assertSame(typed, TypedDigits.plus(typed, "b"))
    }

    @Test
    fun pruneKeepsOnlyKnownCalls() {
        val typed = mapOf("old" to "1", "ended" to "2", "live" to "3")
        assertEquals(mapOf("ended" to "2", "live" to "3"), TypedDigits.prune(typed, setOf("ended", "live")))
        assertSame(typed, TypedDigits.prune(typed, setOf("old", "ended", "live", "other")))
    }

    @Test
    fun keepsOnlyTheLatestDigits() {
        var typed = emptyMap<String, String>()
        repeat(TypedDigits.MAX_LENGTH) { typed = TypedDigits.type(typed, "a", '1') }
        typed = TypedDigits.type(typed, "a", '9')
        assertEquals(TypedDigits.MAX_LENGTH, typed.getValue("a").length)
        assertTrue(typed.getValue("a").endsWith("19"))
    }

    @Test
    fun recognisesPhoneNumbers() {
        listOf("+44", "+447700900123", "12345", "07700900123").forEach {
            assertTrue(it, TypedDigits.looksLikeNumber(it))
        }
        listOf("", "+", "1234", "123#", "*21*", "12+345", "1+").forEach {
            assertFalse(it, TypedDigits.looksLikeNumber(it))
        }
    }
}
