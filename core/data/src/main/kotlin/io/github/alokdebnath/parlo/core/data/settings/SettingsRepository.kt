package io.github.alokdebnath.parlo.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.model.AppearanceSettings
import io.github.alokdebnath.parlo.core.model.AutoRecord
import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.CallBackground
import io.github.alokdebnath.parlo.core.model.CallDisplay
import io.github.alokdebnath.parlo.core.model.CallSettings
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactSettings
import io.github.alokdebnath.parlo.core.model.DarkMode
import io.github.alokdebnath.parlo.core.model.GreetingChoice
import io.github.alokdebnath.parlo.core.model.RecorderMode
import io.github.alokdebnath.parlo.core.model.RecordingSettings
import io.github.alokdebnath.parlo.core.model.ThemeStyle
import io.github.alokdebnath.parlo.core.model.UplinkRoute
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** The user's settings, stored with DataStore. */
interface SettingsRepository {
    val callSettings: Flow<CallSettings>
    val appearance: Flow<AppearanceSettings>
    val contactSettings: Flow<ContactSettings>
    val recordingSettings: Flow<RecordingSettings>
    val callAssistantSettings: Flow<CallAssistantSettings>

    /** Speed dial: key 2–9 to the number it calls. */
    val speedDial: Flow<Map<Int, String>>

    suspend fun updateCallSettings(transform: (CallSettings) -> CallSettings)
    suspend fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings)
    suspend fun updateContactSettings(transform: (ContactSettings) -> ContactSettings)
    suspend fun updateRecordingSettings(transform: (RecordingSettings) -> RecordingSettings)
    suspend fun updateCallAssistantSettings(transform: (CallAssistantSettings) -> CallAssistantSettings)
    suspend fun setSpeedDial(key: Int, number: String?)

    /** All settings as JSON, for backing up. */
    suspend fun exportJson(): String

    /** Restores settings from [exportJson]'s output; returns false if it could not be read. */
    suspend fun importJson(json: String): Boolean
}

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
internal class DataStoreSettingsRepository @Inject constructor(@ApplicationContext context: Context) :
    SettingsRepository {
    private val store = context.settingsStore
    private val appStorage = listOfNotNull(context.filesDir, context.getExternalFilesDir(null))
        .map { it.canonicalPath + java.io.File.separator }

    override val callSettings: Flow<CallSettings> = store.data.map { it.toCallSettings() }

    override val appearance: Flow<AppearanceSettings> = store.data.map { it.toAppearance() }

    override val contactSettings: Flow<ContactSettings> = store.data.map { it.toContactSettings() }

    override val recordingSettings: Flow<RecordingSettings> = store.data.map { it.toRecordingSettings() }

    override val callAssistantSettings: Flow<CallAssistantSettings> =
        store.data.map { it.toCallAssistantSettings() }

    override suspend fun updateCallAssistantSettings(transform: (CallAssistantSettings) -> CallAssistantSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toCallAssistantSettings())
            prefs[Keys.assistantEnabled] = next.enabled
            prefs[Keys.assistantRingSeconds] = next.ringSeconds
            prefs[Keys.assistantMaxSeconds] = next.maxMessageSeconds
            prefs[Keys.assistantSkipContacts] = next.skipContacts
            prefs[Keys.assistantGreeting] = next.greeting.name
            prefs[Keys.assistantGreetingText] = next.greetingText
            prefs[Keys.assistantGreetingFile] = next.greetingFilePath
            prefs[Keys.assistantRoute] = next.uplinkRoute.name
        }
    }

    private fun Preferences.toCallAssistantSettings() = CallAssistantSettings(
        enabled = this[Keys.assistantEnabled] ?: false,
        ringSeconds = (this[Keys.assistantRingSeconds] ?: CallAssistantSettings.DEFAULT_RING_SECONDS)
            .coerceIn(CallAssistantSettings.MIN_RING_SECONDS, CallAssistantSettings.MAX_RING_SECONDS),
        maxMessageSeconds = (this[Keys.assistantMaxSeconds] ?: CallAssistantSettings.DEFAULT_MAX_MESSAGE_SECONDS)
            .coerceIn(CallAssistantSettings.MIN_MESSAGE_SECONDS, CallAssistantSettings.MAX_MESSAGE_SECONDS),
        skipContacts = this[Keys.assistantSkipContacts] ?: true,
        greeting = enumOrDefault(this[Keys.assistantGreeting], GreetingChoice.Spoken),
        greetingText = this[Keys.assistantGreetingText].orEmpty(),
        greetingFilePath = this[Keys.assistantGreetingFile].orEmpty(),
        uplinkRoute = enumOrDefault(this[Keys.assistantRoute], UplinkRoute.Auto),
    )

    override suspend fun updateRecordingSettings(transform: (RecordingSettings) -> RecordingSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toRecordingSettings())
            prefs[Keys.autoRecord] = next.autoRecord.name
            prefs[Keys.recorderMode] = next.mode.name
            if (next.selectedNumbers.isEmpty()) {
                prefs.remove(Keys.recordNumbers)
            } else {
                prefs[Keys.recordNumbers] = next.selectedNumbers.sorted().joinToString(MESSAGE_SEPARATOR)
            }
        }
    }

    private fun Preferences.toRecordingSettings() = RecordingSettings(
        autoRecord = enumOrDefault(this[Keys.autoRecord], AutoRecord.Off),
        selectedNumbers = this[Keys.recordNumbers]?.split(MESSAGE_SEPARATOR)?.filter { it.isNotEmpty() }?.toSet()
            ?: emptySet(),
        mode = enumOrDefault(this[Keys.recorderMode], RecorderMode.KeepRunning),
    )

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default

    override val speedDial: Flow<Map<Int, String>> = store.data.map { prefs ->
        (2..9).mapNotNull { key -> prefs[speedDialKey(key)]?.let { key to it } }.toMap()
    }

    override suspend fun setSpeedDial(key: Int, number: String?) {
        require(key in 2..9) { "Speed dial keys are 2 to 9" }
        store.edit { prefs ->
            if (number.isNullOrBlank()) {
                prefs.remove(speedDialKey(key))
            } else {
                prefs[speedDialKey(key)] =
                    number
            }
        }
    }

    private fun speedDialKey(key: Int) = stringPreferencesKey("speed_dial_$key")

    override suspend fun exportJson(): String {
        val prefs = store.data.first()
        val json = org.json.JSONObject()
        prefs.asMap().forEach { (key, value) -> json.put(key.name, value) }
        return org.json.JSONObject().put("parlo_settings", 1).put("values", json).toString(2)
    }

    override suspend fun importJson(json: String): Boolean = runCatching {
        val values = org.json.JSONObject(json).getJSONObject("values")
        store.edit { prefs ->
            values.keys().forEach { name ->
                // A backup must not point the assistant at a file outside Parlo's own storage.
                if (name == Keys.assistantGreetingFile.name && !inAppStorage(values.optString(name))) return@forEach
                when (val value = values.get(name)) {
                    is Boolean -> prefs[booleanPreferencesKey(name)] = value
                    is Int -> prefs[intPreferencesKey(name)] = value
                    is String -> prefs[stringPreferencesKey(name)] = value
                }
            }
        }
        true
    }.getOrDefault(false)

    private fun inAppStorage(path: String): Boolean {
        val canonical = runCatching { java.io.File(path).canonicalPath }.getOrNull() ?: return false
        return appStorage.any { canonical.startsWith(it) }
    }

    override suspend fun updateContactSettings(transform: (ContactSettings) -> ContactSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toContactSettings())
            prefs[Keys.sortByFamily] = next.sortByFamilyName
            prefs[Keys.familyFirst] = next.familyNameFirst
            val account = next.defaultAccount
            if (account == null) {
                prefs.remove(Keys.defaultAccount)
            } else {
                prefs[Keys.defaultAccount] =
                    listOf(
                        account.name.orEmpty(),
                        account.type.orEmpty(),
                        account.label,
                    ).joinToString(MESSAGE_SEPARATOR)
            }
            // One string rather than a string set, so the JSON backup round-trips it.
            if (next.hiddenAccounts.isEmpty()) {
                prefs.remove(Keys.hiddenAccounts)
            } else {
                prefs[Keys.hiddenAccounts] = next.hiddenAccounts.sorted().joinToString(MESSAGE_SEPARATOR)
            }
        }
    }

    private fun Preferences.toContactSettings() = ContactSettings(
        sortByFamilyName = this[Keys.sortByFamily] ?: false,
        familyNameFirst = this[Keys.familyFirst] ?: false,
        defaultAccount = this[Keys.defaultAccount]?.split(MESSAGE_SEPARATOR)?.takeIf {
            it.size == 3
        }?.let { (name, type, label) ->
            ContactAccount(name.ifEmpty { null }, type.ifEmpty { null }, label)
        },
        hiddenAccounts = this[Keys.hiddenAccounts]?.split(MESSAGE_SEPARATOR)?.filter { it.isNotEmpty() }?.toSet()
            ?: emptySet(),
    )

    override suspend fun updateCallSettings(transform: (CallSettings) -> CallSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toCallSettings())
            prefs[Keys.quickDecline] = next.quickDeclineMessages.joinToString(MESSAGE_SEPARATOR)
            prefs[Keys.volumeUpAnswers] = next.volumeUpAnswers
            prefs[Keys.autoAnswer] = next.autoAnswerOnHeadset
            prefs[Keys.autoAnswerDelay] = next.autoAnswerDelaySeconds
            prefs[Keys.vibrateOnAnswer] = next.vibrateOnAnswer
            prefs[Keys.vibrateOnEnd] = next.vibrateOnEnd
            prefs[Keys.endTone] = next.endTone
            prefs[Keys.proximity] = next.proximityScreenOff
            prefs[Keys.blockUnknown] = next.blockUnknown
            prefs[Keys.blockHidden] = next.blockHidden
            prefs[Keys.callDisplay] = next.callDisplay.name
            prefs[Keys.callBackground] = next.callBackground.name
        }
    }

    override suspend fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toAppearance())
            prefs[Keys.themeStyle] = next.themeStyle.name
            prefs[Keys.darkMode] = next.darkMode.name
        }
    }

    private fun Preferences.toCallSettings(): CallSettings {
        val defaults = CallSettings()
        return CallSettings(
            quickDeclineMessages = this[Keys.quickDecline]?.split(MESSAGE_SEPARATOR)?.filter { it.isNotBlank() }
                ?: defaults.quickDeclineMessages,
            volumeUpAnswers = this[Keys.volumeUpAnswers] ?: defaults.volumeUpAnswers,
            autoAnswerOnHeadset = this[Keys.autoAnswer] ?: defaults.autoAnswerOnHeadset,
            autoAnswerDelaySeconds = this[Keys.autoAnswerDelay] ?: defaults.autoAnswerDelaySeconds,
            vibrateOnAnswer = this[Keys.vibrateOnAnswer] ?: defaults.vibrateOnAnswer,
            vibrateOnEnd = this[Keys.vibrateOnEnd] ?: defaults.vibrateOnEnd,
            endTone = this[Keys.endTone] ?: defaults.endTone,
            proximityScreenOff = this[Keys.proximity] ?: defaults.proximityScreenOff,
            blockUnknown = this[Keys.blockUnknown] ?: defaults.blockUnknown,
            blockHidden = this[Keys.blockHidden] ?: defaults.blockHidden,
            callDisplay =
                this[Keys.callDisplay]?.let { runCatching { CallDisplay.valueOf(it) }.getOrNull() }
                    ?: defaults.callDisplay,
            callBackground = this[Keys.callBackground]?.let { runCatching { CallBackground.valueOf(it) }.getOrNull() }
                ?: defaults.callBackground,
        )
    }

    private fun Preferences.toAppearance() = AppearanceSettings(
        themeStyle =
            this[Keys.themeStyle]?.let { runCatching { ThemeStyle.valueOf(it) }.getOrNull() } ?: ThemeStyle.Adaptive,
        darkMode = this[Keys.darkMode]?.let { runCatching { DarkMode.valueOf(it) }.getOrNull() } ?: DarkMode.System,
    )

    private object Keys {
        val quickDecline = stringPreferencesKey("quick_decline_messages")
        val volumeUpAnswers = booleanPreferencesKey("volume_up_answers")
        val autoAnswer = booleanPreferencesKey("auto_answer_on_headset")
        val autoAnswerDelay = intPreferencesKey("auto_answer_delay_seconds")
        val vibrateOnAnswer = booleanPreferencesKey("vibrate_on_answer")
        val vibrateOnEnd = booleanPreferencesKey("vibrate_on_end")
        val endTone = booleanPreferencesKey("end_tone")
        val proximity = booleanPreferencesKey("proximity_screen_off")
        val blockUnknown = booleanPreferencesKey("block_unknown")
        val blockHidden = booleanPreferencesKey("block_hidden")
        val callDisplay = stringPreferencesKey("call_display")
        val callBackground = stringPreferencesKey("call_background")
        val themeStyle = stringPreferencesKey("theme_style")
        val darkMode = stringPreferencesKey("dark_mode")
        val sortByFamily = booleanPreferencesKey("contacts_sort_by_family")
        val familyFirst = booleanPreferencesKey("contacts_family_first")
        val defaultAccount = stringPreferencesKey("contacts_default_account")
        val hiddenAccounts = stringPreferencesKey("contacts_hidden_accounts")
        val autoRecord = stringPreferencesKey("recording_auto")
        val recordNumbers = stringPreferencesKey("recording_numbers")
        val recorderMode = stringPreferencesKey("recording_mode")
        val assistantEnabled = booleanPreferencesKey("assistant_enabled")
        val assistantRingSeconds = intPreferencesKey("assistant_ring_seconds")
        val assistantMaxSeconds = intPreferencesKey("assistant_max_seconds")
        val assistantSkipContacts = booleanPreferencesKey("assistant_skip_contacts")
        val assistantGreeting = stringPreferencesKey("assistant_greeting")
        val assistantGreetingText = stringPreferencesKey("assistant_greeting_text")
        val assistantGreetingFile = stringPreferencesKey("assistant_greeting_file")
        val assistantRoute = stringPreferencesKey("assistant_route")
    }

    private companion object {
        /** Unit separator: cannot appear in a typed message. */
        const val MESSAGE_SEPARATOR = "\u001F"
    }
}
