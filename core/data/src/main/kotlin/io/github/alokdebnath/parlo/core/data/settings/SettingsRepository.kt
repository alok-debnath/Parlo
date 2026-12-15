package io.github.alokdebnath.parlo.core.data.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.model.AppearanceSettings
import io.github.alokdebnath.parlo.core.model.AutoRecord
import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.CallSettings
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactSettings
import io.github.alokdebnath.parlo.core.model.DarkMode
import io.github.alokdebnath.parlo.core.model.MessagingSettings
import io.github.alokdebnath.parlo.core.model.RecorderMode
import io.github.alokdebnath.parlo.core.model.RecordingSettings
import io.github.alokdebnath.parlo.core.model.ThemeStyle
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import org.json.JSONObject

/** The settings the settings screens show, as last read from disk. */
data class SettingsSnapshot(
    val call: CallSettings,
    val contacts: ContactSettings,
    val appearance: AppearanceSettings,
    val assistant: CallAssistantSettings,
)

/** The user's settings, stored with DataStore. */
interface SettingsRepository {
    /**
     * The settings already read into memory, or null for the first moments after the process starts. A screen
     * builds its first frame from this, so it never opens on a placeholder; changes keep arriving here.
     */
    val snapshot: StateFlow<SettingsSnapshot?>

    val callSettings: Flow<CallSettings>
    val appearance: Flow<AppearanceSettings>
    val contactSettings: Flow<ContactSettings>
    val recordingSettings: Flow<RecordingSettings>
    val callAssistantSettings: Flow<CallAssistantSettings>
    val messagingSettings: Flow<MessagingSettings>

    /** Speed dial: key 2–9 to the number it calls. */
    val speedDial: Flow<Map<Int, String>>

    /** Whether the first-run setup was finished, skipped or found unnecessary; it never shows again. */
    val setupDone: Flow<Boolean>

    suspend fun markSetupDone()

    suspend fun updateCallSettings(transform: (CallSettings) -> CallSettings)
    suspend fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings)
    suspend fun updateContactSettings(transform: (ContactSettings) -> ContactSettings)
    suspend fun updateRecordingSettings(transform: (RecordingSettings) -> RecordingSettings)
    suspend fun updateCallAssistantSettings(transform: (CallAssistantSettings) -> CallAssistantSettings)
    suspend fun updateMessagingSettings(transform: (MessagingSettings) -> MessagingSettings)
    suspend fun setSpeedDial(key: Int, number: String?)

    /** All settings as JSON, for backing up. */
    suspend fun exportJson(): String

    /** Restores settings from [exportJson]'s output; returns false if it could not be read. */
    suspend fun importJson(json: String): Boolean
}

private const val TAG = "SettingsRepository"
private const val RETRY_DELAY_MS = 500L
private const val MAX_RETRY_STEPS = 10L

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Singleton
internal class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext context: Context,
    @ApplicationScope appScope: CoroutineScope,
) : SettingsRepository {
    private val store = context.settingsStore

    // Read once at start-up and kept hot, so a screen opened later finds the values already in memory.
    private val stored: StateFlow<Preferences?> = store.data
        .retryWhen { error, attempt ->
            Log.w(TAG, "Settings could not be read, retrying", error)
            delay(RETRY_DELAY_MS * (attempt + 1).coerceAtMost(MAX_RETRY_STEPS))
            error is IOException
        }
        // Anything that is not a read failure would end the app scope's job; settle on defaults instead.
        .catch { error ->
            Log.e(TAG, "Settings could not be read", error)
            emit(emptyPreferences())
        }
        .stateIn(appScope, SharingStarted.Eagerly, null)
    private val loaded = stored.filterNotNull()

    override val snapshot: StateFlow<SettingsSnapshot?> = loaded
        .map {
            SettingsSnapshot(
                it.toCallSettings(),
                it.toContactSettings(),
                it.toAppearance(),
                it.toCallAssistantSettings(),
            )
        }
        .distinctUntilChanged()
        .stateIn(appScope, SharingStarted.Eagerly, null)
    private val appStorage = listOfNotNull(context.filesDir, context.getExternalFilesDir(null))
        .map { it.canonicalPath + File.separator }

    override val callSettings: Flow<CallSettings> = loaded.map { it.toCallSettings() }.distinctUntilChanged()

    override val appearance: Flow<AppearanceSettings> = loaded.map { it.toAppearance() }.distinctUntilChanged()

    override val contactSettings: Flow<ContactSettings> = loaded.map { it.toContactSettings() }.distinctUntilChanged()

    override val recordingSettings: Flow<RecordingSettings> = loaded.map {
        it.toRecordingSettings()
    }.distinctUntilChanged()

    override val callAssistantSettings: Flow<CallAssistantSettings> =
        loaded.map { it.toCallAssistantSettings() }.distinctUntilChanged()

    override suspend fun updateCallAssistantSettings(transform: (CallAssistantSettings) -> CallAssistantSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toCallAssistantSettings())
            prefs.write(next)
        }
    }

    override suspend fun updateRecordingSettings(transform: (RecordingSettings) -> RecordingSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toRecordingSettings())
            prefs[Keys.autoRecord] = next.autoRecord.name
            prefs[Keys.recorderMode] = next.mode.name
            next.restartByItself?.let { prefs[Keys.restartByItself] = it } ?: prefs.remove(Keys.restartByItself)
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
        restartByItself = this[Keys.restartByItself],
    )

    override val messagingSettings: Flow<MessagingSettings> =
        loaded.map { it.toMessagingSettings() }.distinctUntilChanged()

    override suspend fun updateMessagingSettings(transform: (MessagingSettings) -> MessagingSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toMessagingSettings())
            prefs[Keys.deliveryReports] = next.deliveryReports
            prefs[Keys.groupAsMms] = next.groupAsMms
            prefs[Keys.autoDownloadMms] = next.autoDownloadMms
            prefs[Keys.sendDelay] = next.sendDelaySeconds
            prefs[Keys.copyCodes] = next.copyCodes
            prefs[Keys.deleteCodesAfter] = next.deleteCodesAfterHours
            prefs[Keys.deleteOffersAfter] = next.deleteOffersAfterDays
            prefs[Keys.messageSounds] = next.sounds
            prefs[Keys.simpleCharacters] = next.simpleCharacters
            prefs[Keys.linkPreviews] = next.linkPreviews
            prefs[Keys.textScale] = next.textScale.coerceIn(MessagingSettings.TEXT_SCALES)
        }
    }

    private fun Preferences.toMessagingSettings(): MessagingSettings {
        val defaults = MessagingSettings()
        return MessagingSettings(
            deliveryReports = this[Keys.deliveryReports] ?: defaults.deliveryReports,
            groupAsMms = this[Keys.groupAsMms] ?: defaults.groupAsMms,
            autoDownloadMms = this[Keys.autoDownloadMms] ?: defaults.autoDownloadMms,
            sendDelaySeconds = (this[Keys.sendDelay] ?: defaults.sendDelaySeconds)
                .takeIf { it in MessagingSettings.SEND_DELAYS } ?: defaults.sendDelaySeconds,
            copyCodes = this[Keys.copyCodes] ?: defaults.copyCodes,
            deleteCodesAfterHours =
                (this[Keys.deleteCodesAfter] ?: 0).takeIf { it in MessagingSettings.CODE_LIFETIMES } ?: 0,
            deleteOffersAfterDays =
                (this[Keys.deleteOffersAfter] ?: 0).takeIf { it in MessagingSettings.OFFER_LIFETIMES } ?: 0,
            sounds = this[Keys.messageSounds] ?: defaults.sounds,
            simpleCharacters = this[Keys.simpleCharacters] ?: defaults.simpleCharacters,
            linkPreviews = this[Keys.linkPreviews] ?: defaults.linkPreviews,
            textScale = (this[Keys.textScale] ?: defaults.textScale).coerceIn(MessagingSettings.TEXT_SCALES),
        )
    }

    override val speedDial: Flow<Map<Int, String>> = loaded.map { values ->
        (2..9).mapNotNull { key -> values[speedDialKey(key)]?.let { key to it } }.toMap()
    }.distinctUntilChanged()

    override suspend fun setSpeedDial(key: Int, number: String?) {
        require(key in 2..9) { "Speed dial keys are 2 to 9" }
        store.edit { prefs ->
            if (number.isNullOrBlank()) {
                prefs.remove(speedDialKey(key))
            } else {
                prefs[speedDialKey(key)] = number
            }
        }
    }

    override val setupDone: Flow<Boolean> = loaded.map { it[Keys.setupDone] ?: false }.distinctUntilChanged()

    override suspend fun markSetupDone() {
        store.edit { it[Keys.setupDone] = true }
    }

    private fun speedDialKey(key: Int) = stringPreferencesKey("speed_dial_$key")

    override suspend fun exportJson(): String {
        val prefs = store.data.first()
        val json = JSONObject()
        prefs.asMap().forEach { (key, value) -> json.put(key.name, value) }
        return JSONObject().put("parlo_settings", 1).put("values", json).toString(2)
    }

    override suspend fun importJson(json: String): Boolean = runCatching {
        val values = JSONObject(json).getJSONObject("values")
        store.edit { prefs ->
            values.keys().forEach { name ->
                // A backup must not point the assistant at a file outside Parlo's own storage.
                if (name in AssistantKeys.files && !inAppStorage(values.optString(name))) return@forEach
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
        val canonical = runCatching { File(path).canonicalPath }.getOrNull() ?: return false
        return appStorage.any { canonical.startsWith(it) }
    }

    override suspend fun updateContactSettings(transform: (ContactSettings) -> ContactSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toContactSettings())
            prefs[Keys.sortByFamily] = next.sortByFamilyName
            prefs[Keys.familyFirst] = next.familyNameFirst
            prefs[Keys.askForAccount] = next.askForAccount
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
        askForAccount = this[Keys.askForAccount] ?: false,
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
            val previous = prefs.toCallSettings()
            val next = transform(previous)
            prefs[Keys.quickDecline] = next.quickDeclineMessages.joinToString(MESSAGE_SEPARATOR)
            prefs[Keys.volumeUpAnswers] = next.volumeUpAnswers
            prefs[Keys.autoAnswer] = next.autoAnswerOnHeadset
            prefs[Keys.autoAnswerDelay] = next.autoAnswerDelaySeconds
            prefs[Keys.vibrateOnAnswer] = next.vibrateOnAnswer
            prefs[Keys.vibrateOnEnd] = next.vibrateOnEnd
            prefs[Keys.endTone] = next.endTone
            prefs[Keys.proximity] = next.proximityScreenOff
            prefs[Keys.keepTypedDigits] = next.keepTypedDigits
            prefs[Keys.blockUnknown] = next.blockUnknown
            prefs[Keys.blockHidden] = next.blockHidden
            prefs[Keys.callDisplay] = next.callDisplay.name
            prefs.writeCallStyle(previous.callStyle, next.callStyle)
        }
    }

    override suspend fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toAppearance())
            prefs[Keys.themeStyle] = next.themeStyle.name
            prefs[Keys.darkMode] = next.darkMode.name
            prefs[Keys.blurEffects] = next.blurEffects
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
            keepTypedDigits = this[Keys.keepTypedDigits] ?: defaults.keepTypedDigits,
            blockUnknown = this[Keys.blockUnknown] ?: defaults.blockUnknown,
            blockHidden = this[Keys.blockHidden] ?: defaults.blockHidden,
            callDisplay = enumOrDefault(this[Keys.callDisplay], defaults.callDisplay),
            callStyle = callStyle(),
        )
    }

    private fun Preferences.toAppearance() = AppearanceSettings(
        themeStyle = enumOrDefault(this[Keys.themeStyle], ThemeStyle.Adaptive),
        darkMode = enumOrDefault(this[Keys.darkMode], DarkMode.System),
        blurEffects = this[Keys.blurEffects] ?: true,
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
        val keepTypedDigits = booleanPreferencesKey("keep_typed_digits")
        val blockUnknown = booleanPreferencesKey("block_unknown")
        val blockHidden = booleanPreferencesKey("block_hidden")
        val callDisplay = stringPreferencesKey("call_display")
        val themeStyle = stringPreferencesKey("theme_style")
        val darkMode = stringPreferencesKey("dark_mode")
        val blurEffects = booleanPreferencesKey("blur_effects")
        val setupDone = booleanPreferencesKey("setup_done")
        val sortByFamily = booleanPreferencesKey("contacts_sort_by_family")
        val familyFirst = booleanPreferencesKey("contacts_family_first")
        val askForAccount = booleanPreferencesKey("contacts_ask_for_account")
        val defaultAccount = stringPreferencesKey("contacts_default_account")
        val hiddenAccounts = stringPreferencesKey("contacts_hidden_accounts")
        val autoRecord = stringPreferencesKey("recording_auto")
        val recordNumbers = stringPreferencesKey("recording_numbers")
        val recorderMode = stringPreferencesKey("recording_mode")
        val restartByItself = booleanPreferencesKey("recording_restart_by_itself")
        val deliveryReports = booleanPreferencesKey("messages_delivery_reports")
        val groupAsMms = booleanPreferencesKey("messages_group_as_mms")
        val autoDownloadMms = booleanPreferencesKey("messages_auto_download_mms")
        val sendDelay = intPreferencesKey("messages_send_delay_seconds")
        val copyCodes = booleanPreferencesKey("messages_copy_codes")
        val deleteCodesAfter = intPreferencesKey("messages_delete_codes_after_hours")
        val deleteOffersAfter = intPreferencesKey("messages_delete_offers_after_days")
        val messageSounds = booleanPreferencesKey("messages_sounds")
        val simpleCharacters = booleanPreferencesKey("messages_simple_characters")
        val linkPreviews = booleanPreferencesKey("messages_link_previews")
        val textScale = floatPreferencesKey("messages_text_scale")
    }

    private companion object {
        /** Unit separator: cannot appear in a typed message. */
        const val MESSAGE_SEPARATOR = "\u001F"
    }
}
