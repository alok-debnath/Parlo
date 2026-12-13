package io.github.alokdebnath.parlo.core.data.settings

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.Greeting
import io.github.alokdebnath.parlo.core.model.GreetingChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CallAssistantPreferencesTest {
    @Test
    fun `settings saved before there were two greetings keep their greeting`() {
        val old = preferencesOf(
            AssistantKeys.enabled to true,
            AssistantKeys.standard.kind to GreetingChoice.RecordedFile.name,
            AssistantKeys.standard.text to "Hello",
            AssistantKeys.standard.file to "/data/greeting.wav",
        )
        val settings = old.toCallAssistantSettings()
        assertEquals(
            Greeting(GreetingChoice.RecordedFile, text = "Hello", languageTag = "", filePath = "/data/greeting.wav"),
            settings.greeting,
        )
        assertFalse(settings.separateUnknownGreeting)
        assertEquals(Greeting(), settings.unknownGreeting)
    }

    @Test
    fun `nothing saved reads as the defaults`() {
        assertEquals(CallAssistantSettings(), preferencesOf().toCallAssistantSettings())
    }

    @Test
    fun `both greetings survive a write and read`() {
        val settings = CallAssistantSettings(
            enabled = true,
            greeting = Greeting(GreetingChoice.Spoken, "Hi", "fr-FR"),
            separateUnknownGreeting = true,
            unknownGreeting = Greeting(GreetingChoice.RecordedFile, filePath = "/data/unknown.wav"),
        )
        val prefs = mutablePreferencesOf().apply { write(settings) }
        assertEquals(settings, prefs.toCallAssistantSettings())
    }

    @Test
    fun `an unknown greeting kind falls back to spoken`() {
        val prefs = preferencesOf(AssistantKeys.unknown.kind to "Gone")
        assertEquals(GreetingChoice.Spoken, prefs.toCallAssistantSettings().unknownGreeting.kind)
    }
}
