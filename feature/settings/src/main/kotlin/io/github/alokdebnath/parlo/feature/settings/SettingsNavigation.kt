package io.github.alokdebnath.parlo.feature.settings

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object SettingsKey : NavKey

/** One page of settings, opened from the main list. */
@Serializable
enum class SettingsPage : NavKey {
    BlockNumbers,
    Recording,
    CallDisplay,
    CallAlerts,
    Answering,
    QuickDecline,
    Contacts,
    Appearance,
    Backup,
    About,
}

@Serializable
data class SettingsPageKey(val page: SettingsPage) : NavKey

interface SettingsNavigator {
    fun open(page: SettingsPage)
    fun openRecording()
    fun back()
}
