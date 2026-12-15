package io.github.alokdebnath.parlo.core.messaging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MmsTextTest {
    /** How the store keeps a subject: its bytes read as ISO-8859-1. */
    private fun stored(text: String) = String(text.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1)

    @Test
    fun `a utf-8 subject reads back as written`() {
        assertEquals("नमस्ते 👋", MmsText.decode(stored("नमस्ते 👋"), 106))
    }

    @Test
    fun `an unknown charset leaves the text as stored`() {
        assertEquals("Hello", MmsText.decode("Hello", 9999))
    }

    @Test
    fun `no subject stays none`() {
        assertNull(MmsText.decode(null, 106))
    }
}
