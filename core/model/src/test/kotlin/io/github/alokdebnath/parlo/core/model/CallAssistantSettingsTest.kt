package io.github.alokdebnath.parlo.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class CallAssistantSettingsTest {
    private val everyone = Greeting(GreetingChoice.Spoken, text = "everyone")
    private val strangers = Greeting(GreetingChoice.ToneOnly)

    @Test
    fun `one greeting is for every caller by default`() {
        val settings = CallAssistantSettings(greeting = everyone, unknownGreeting = strangers)
        assertEquals(everyone, settings.greetingFor(callerIsContact = true))
        assertEquals(everyone, settings.greetingFor(callerIsContact = false))
    }

    @Test
    fun `a separate greeting is for callers who are not contacts only`() {
        val settings =
            CallAssistantSettings(greeting = everyone, separateUnknownGreeting = true, unknownGreeting = strangers)
        assertEquals(everyone, settings.greetingFor(callerIsContact = true))
        assertEquals(strangers, settings.greetingFor(callerIsContact = false))
    }

    @Test
    fun `a greeting is changed by its slot`() {
        val settings = CallAssistantSettings(greeting = everyone, unknownGreeting = strangers)
        val changed = settings.withGreeting(GreetingSlot.Unknown) { it.copy(languageTag = "de") }
        assertEquals("de", changed.unknownGreeting.languageTag)
        assertEquals(everyone, changed.greeting)
        assertEquals(strangers, changed.greeting(GreetingSlot.Unknown).copy(languageTag = ""))
    }
}
