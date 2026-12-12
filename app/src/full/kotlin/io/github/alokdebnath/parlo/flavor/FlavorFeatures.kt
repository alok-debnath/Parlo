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

    val recorderSettingsKey: NavKey = RecorderSettingsKey

    fun EntryProviderScope<NavKey>.flavorEntries(
        onBack: () -> Unit,
        onOpenRecordings: () -> Unit,
        navigate: (NavKey) -> Unit,
    ) {
        entry<RecorderSettingsKey> {
            RecorderSettingsScreen(
                onBack = onBack,
                onOpenRecordings = onOpenRecordings,
                onOpenCallAssistant = { navigate(CallAssistantSettingsKey) },
            )
        }
        // The only way in is from Record calls, so going back there is popping this screen.
        entry<CallAssistantSettingsKey> {
            CallAssistantSettingsScreen(onBack = onBack, onOpenRecordCalls = onBack)
        }
    }
}
