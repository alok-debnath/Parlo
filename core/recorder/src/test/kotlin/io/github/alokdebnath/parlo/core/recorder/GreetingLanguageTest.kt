package io.github.alokdebnath.parlo.core.recorder

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GreetingLanguageTest {
    private val translated = setOf("en", "fr", "hi")
    private val has: (Locale) -> Boolean = { it.language in translated }

    private fun pick(chosen: String?, vararg device: String) = GreetingLanguage.builtInTextLocale(
        chosen?.let(Locale::forLanguageTag),
        device.map(Locale::forLanguageTag),
        has,
    )

    @Test
    fun `the chosen language wins when Parlo has its text`() {
        assertEquals("fr", pick("fr-CA", "hi-IN").language)
    }

    @Test
    fun `falls back to the phone's language when the chosen one has no text`() {
        assertEquals("hi", pick("de-DE", "hi-IN", "en-US").language)
    }

    @Test
    fun `follows the phone's languages in order when none is chosen`() {
        assertEquals("fr", pick(null, "de-DE", "fr-FR", "hi-IN").language)
    }

    @Test
    fun `ends on English when nothing matches`() {
        assertEquals(Locale.ENGLISH, pick("de-DE", "ja-JP"))
        assertEquals(Locale.ENGLISH, pick(null))
    }

    @Test
    fun `a blank or malformed tag means follow the phone`() {
        assertNull(GreetingLanguage.parse(""))
        assertNull(GreetingLanguage.parse("  "))
        assertNull(GreetingLanguage.parse("-"))
        assertEquals("fr", GreetingLanguage.parse("fr-FR")?.language)
    }
}
