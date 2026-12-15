package io.github.alokdebnath.parlo.core.messaging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SimpleCharactersTest {
    private fun simple(text: String) = SimpleCharacters.simplify(text)

    @Test
    fun `smart quotes dashes and the ellipsis become plain`() {
        assertEquals("\"It's\" - ok...", simple("“It’s” – ok…"))
    }

    @Test
    fun `no-break and other spaces become a space`() {
        assertEquals("a b c d", simple("a b c　d"))
    }

    @Test
    fun `accents outside the GSM alphabet come off`() {
        assertEquals("Zolc Dvorak", simple("\u017Bo\u0142\u0107 Dvo\u0159\u00E1k"))
    }

    @Test
    fun `letters in the GSM alphabet stay`() {
        val text = "café über niño £ ß"
        assertEquals(text, simple(text))
    }

    @Test
    fun `ligatures and stroked letters are spelled out`() {
        assertEquals("L OE d", simple("Ł Œ đ"))
    }

    @Test
    fun `other scripts and emoji are left alone`() {
        val text = "नमस्ते മലയാളം 😀 ₹"
        assertEquals(text, simple(text))
    }

    @Test
    fun `plain text comes back untouched`() {
        val text = "Hello, world 123"
        assertSame(text, simple(text))
    }

    @Test
    fun `mixed text keeps what it should`() {
        assertEquals("Meet at 5 - ok? 😀", simple("Meet at 5 — ok? 😀"))
    }
}
