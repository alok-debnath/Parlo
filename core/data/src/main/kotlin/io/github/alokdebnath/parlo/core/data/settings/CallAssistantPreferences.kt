package io.github.alokdebnath.parlo.core.data.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.Greeting
import io.github.alokdebnath.parlo.core.model.GreetingChoice
import io.github.alokdebnath.parlo.core.model.UplinkRoute

/**
 * How the call assistant's settings are stored. The greeting keys are the ones the assistant had
 * before it had two greetings, so a user who set one up keeps it as the standard greeting; the
 * unknown caller's greeting and the voice languages are new keys that read as their defaults
 * until they are set.
 */
internal object AssistantKeys {
    val enabled = booleanPreferencesKey("assistant_enabled")
    val ringSeconds = intPreferencesKey("assistant_ring_seconds")
    val maxSeconds = intPreferencesKey("assistant_max_seconds")
    val skipContacts = booleanPreferencesKey("assistant_skip_contacts")
    val route = stringPreferencesKey("assistant_route")
    val separateUnknown = booleanPreferencesKey("assistant_unknown_separate")

    val standard = GreetingKeys(
        kind = stringPreferencesKey("assistant_greeting"),
        text = stringPreferencesKey("assistant_greeting_text"),
        language = stringPreferencesKey("assistant_greeting_language"),
        file = stringPreferencesKey("assistant_greeting_file"),
    )
    val unknown = GreetingKeys(
        kind = stringPreferencesKey("assistant_unknown_greeting"),
        text = stringPreferencesKey("assistant_unknown_greeting_text"),
        language = stringPreferencesKey("assistant_unknown_greeting_language"),
        file = stringPreferencesKey("assistant_unknown_greeting_file"),
    )

    /** Recorded files a backup could name: each must be checked before it is restored. */
    val files = setOf(standard.file.name, unknown.file.name)
}

internal class GreetingKeys(
    val kind: Preferences.Key<String>,
    val text: Preferences.Key<String>,
    val language: Preferences.Key<String>,
    val file: Preferences.Key<String>,
)

internal inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default

internal fun Preferences.toCallAssistantSettings() = CallAssistantSettings(
    enabled = this[AssistantKeys.enabled] ?: false,
    ringSeconds = (this[AssistantKeys.ringSeconds] ?: CallAssistantSettings.DEFAULT_RING_SECONDS)
        .coerceIn(CallAssistantSettings.MIN_RING_SECONDS, CallAssistantSettings.MAX_RING_SECONDS),
    maxMessageSeconds = (this[AssistantKeys.maxSeconds] ?: CallAssistantSettings.DEFAULT_MAX_MESSAGE_SECONDS)
        .coerceIn(CallAssistantSettings.MIN_MESSAGE_SECONDS, CallAssistantSettings.MAX_MESSAGE_SECONDS),
    skipContacts = this[AssistantKeys.skipContacts] ?: false,
    greeting = greeting(AssistantKeys.standard),
    separateUnknownGreeting = this[AssistantKeys.separateUnknown] ?: false,
    unknownGreeting = greeting(AssistantKeys.unknown),
    uplinkRoute = enumOrDefault(this[AssistantKeys.route], UplinkRoute.Auto),
)

private fun Preferences.greeting(keys: GreetingKeys) = Greeting(
    kind = enumOrDefault(this[keys.kind], GreetingChoice.Spoken),
    text = this[keys.text].orEmpty(),
    languageTag = this[keys.language].orEmpty(),
    filePath = this[keys.file].orEmpty(),
)

internal fun MutablePreferences.write(settings: CallAssistantSettings) {
    this[AssistantKeys.enabled] = settings.enabled
    this[AssistantKeys.ringSeconds] = settings.ringSeconds
    this[AssistantKeys.maxSeconds] = settings.maxMessageSeconds
    this[AssistantKeys.skipContacts] = settings.skipContacts
    this[AssistantKeys.route] = settings.uplinkRoute.name
    this[AssistantKeys.separateUnknown] = settings.separateUnknownGreeting
    write(AssistantKeys.standard, settings.greeting)
    write(AssistantKeys.unknown, settings.unknownGreeting)
}

private fun MutablePreferences.write(keys: GreetingKeys, greeting: Greeting) {
    this[keys.kind] = greeting.kind.name
    this[keys.text] = greeting.text
    this[keys.language] = greeting.languageTag
    this[keys.file] = greeting.filePath
}
