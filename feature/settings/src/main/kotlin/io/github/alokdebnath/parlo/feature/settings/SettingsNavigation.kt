package io.github.alokdebnath.parlo.feature.settings

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object SettingsKey : NavKey

/** One page of settings, opened from the main list. */
@Serializable
enum class SettingsPage : NavKey {
    BlockNumbers,
    CallDisplay,
    CallAlerts,
    Answering,
    QuickDecline,
    Contacts,
    Appearance,
    Backup,
    About,
    Licence,
    Notices,
}

@Serializable
data class SettingsPageKey(val page: SettingsPage) : NavKey

interface SettingsNavigator {
    /** False in builds without call recording; Settings then leaves "Record calls" out. */
    val recordingAvailable: Boolean

    fun open(page: SettingsPage)
    fun openRecordingSettings()
    fun back()
}
