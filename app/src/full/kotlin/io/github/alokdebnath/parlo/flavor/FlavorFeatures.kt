package io.github.alokdebnath.parlo.flavor

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.feature.recorder.CallAssistantSettingsKey
import io.github.alokdebnath.parlo.feature.recorder.CallAssistantSettingsScreen
import io.github.alokdebnath.parlo.feature.recorder.RecorderSettingsKey
import io.github.alokdebnath.parlo.feature.recorder.RecorderSettingsScreen

/** What the full build (GitHub releases, F-Droid) adds on top of the shared app: call recording. */
internal object FlavorFeatures {
    const val RECORDING = true

    /** Whether the call assistant exists, so there are voice messages to open. */
    const val VOICEMAIL = true

    val recorderSettingsKey: NavKey = RecorderSettingsKey

    /** Parlo's own voicemail, which Settings opens instead of the carrier's. */
    val voicemailKey: NavKey = CallAssistantSettingsKey

    fun EntryProviderScope<NavKey>.flavorEntries(
        onBack: () -> Unit,
        onOpenRecordings: () -> Unit,
        onOpenVoiceMessages: () -> Unit,
        navigate: (NavKey) -> Unit,
    ) {
        entry<RecorderSettingsKey> {
            RecorderSettingsScreen(
                onBack = onBack,
                onOpenRecordings = onOpenRecordings,
                onOpenCallAssistant = { navigate(CallAssistantSettingsKey) },
            )
        }
        // Reached from Settings and from Record calls; both can be asked to set up the recorder.
        entry<CallAssistantSettingsKey> {
            CallAssistantSettingsScreen(
                onBack = onBack,
                onOpenRecordCalls = { navigate(RecorderSettingsKey) },
                onOpenVoiceMessages = onOpenVoiceMessages,
            )
        }
    }
}
