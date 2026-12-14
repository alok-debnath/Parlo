package io.github.alokdebnath.parlo.flavor

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey

/**
 * The Play Store build: no call recording. The recorder pairs with wireless debugging and runs
 * code as the shell user, which Play's policies don't allow, so its modules are not part of this
 * build at all.
 */
internal object FlavorFeatures {
    const val RECORDING = false

    const val VOICEMAIL = false

    val recorderSettingsKey: NavKey? = null

    /** No voicemail of its own: Settings opens the carrier's. */
    val voicemailKey: NavKey? = null

    @Suppress("UnusedReceiverParameter", "unused")
    fun EntryProviderScope<NavKey>.flavorEntries(
        onBack: () -> Unit,
        onOpenRecordings: () -> Unit,
        onOpenVoiceMessages: () -> Unit,
        navigate: (NavKey) -> Unit,
    ) = Unit
}
