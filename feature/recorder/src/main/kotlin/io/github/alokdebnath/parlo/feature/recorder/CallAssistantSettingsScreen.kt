package io.github.alokdebnath.parlo.feature.recorder

import android.Manifest
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.telephony.TelephonyManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.RadioRow
import io.github.alokdebnath.parlo.core.designsystem.component.SliderRow
import io.github.alokdebnath.parlo.core.designsystem.component.SwitchRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.rememberIntentLauncher
import io.github.alokdebnath.parlo.core.designsystem.component.singleCard
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.GreetingChoice
import io.github.alokdebnath.parlo.core.model.GreetingSlot
import io.github.alokdebnath.parlo.core.model.UplinkRoute
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object CallAssistantSettingsKey : NavKey

/** Settings → Record calls → Call assistant. */
@Composable
fun CallAssistantSettingsScreen(
    onBack: () -> Unit,
    onOpenRecordCalls: () -> Unit,
    onOpenVoiceMessages: () -> Unit,
    viewModel: CallAssistantSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val settings = state.settings
    val context = LocalContext.current
    val openSettings = rememberIntentLauncher()
    val activity = LocalActivity.current
    var micDenied by rememberSaveable { mutableStateOf(false) }
    // The greeting being recorded while the permission dialog is up, and the one whose language is being picked.
    var micSlot by rememberSaveable { mutableStateOf(GreetingSlot.Standard) }
    var languageSlot by rememberSaveable { mutableStateOf<GreetingSlot?>(null) }
    var micBlocked by rememberSaveable { mutableStateOf(false) }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micDenied = !granted
        // Once Android stops showing the dialog, only system Settings can grant it.
        micBlocked = !granted && activity?.let {
            !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO)
        } == true
        if (granted) viewModel.startRecording(micSlot)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onScreenStopped() }
    // Back from installing a voice: ask the engine again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshVoices() }
    val actions = GreetingActions(
        viewModel = viewModel,
        onRecord = { slot ->
            micSlot = slot
            if (viewModel.hasMicPermission()) {
                viewModel.startRecording(slot)
            } else {
                micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onPickLanguage = { slot -> languageSlot = slot },
        onInstallVoice = { openSettings(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) },
    )
    LargeHeaderList(
        title = stringResource(R.string.feature_recorder_assistant),
        navigationIcon = {
            ParloBackButton(onBack)
        },
    ) {
        state.message?.let { notice ->
            singleCard("message") {
                Notice(text = stringResource(notice), actionLabel = null, onAction = viewModel::dismissMessage)
            }
        }
        if (!state.recorderSetUp) {
            singleCard("setup") { NotSetUpCard(onOpenRecordCalls) }
        }
        cardGroup(
            "enabled",
            rows = listOf {
                SwitchRow(
                    title = stringResource(R.string.feature_recorder_assistant_enable),
                    subtitle = stringResource(R.string.feature_recorder_assistant_enable_summary),
                    checked = settings.enabled,
                    onCheckedChange = { on -> viewModel.update { it.copy(enabled = on) } },
                )
            },
        )
        // The messages already taken stay reachable while the assistant is off.
        cardGroup(
            "messages",
            rows = listOf {
                ParloRow(
                    title = stringResource(R.string.feature_recorder_voice_messages),
                    onClick = onOpenVoiceMessages,
                )
            },
        )
        // Everything below belongs to the assistant: it eases away while the assistant is off.
        if (settings.enabled) {
            cardGroup(
                "limits",
                rows = listOf(
                    {
                        SliderRow(
                            title = stringResource(R.string.feature_recorder_assistant_ring),
                            value = settings.ringSeconds,
                            range = CallAssistantSettings.MIN_RING_SECONDS..CallAssistantSettings.MAX_RING_SECONDS,
                            step = 5,
                            onChange = { seconds -> viewModel.update { it.copy(ringSeconds = seconds) } },
                            valueText = { resources.getString(R.string.feature_recorder_assistant_seconds, it) },
                        )
                    },
                    {
                        SliderRow(
                            title = stringResource(R.string.feature_recorder_assistant_length),
                            value = settings.maxMessageSeconds,
                            range = MESSAGE_SECONDS,
                            step = 10,
                            onChange = { seconds -> viewModel.update { it.copy(maxMessageSeconds = seconds) } },
                            valueText = { resources.getString(R.string.feature_recorder_assistant_seconds, it) },
                        )
                    },
                ),
            )
            // Whether the carrier's own voicemail would take the call first, and the fix.
            singleCard("carrier-timer") { CarrierVoicemailCard(ringSeconds = settings.ringSeconds) }
            cardGroup(
                "skip",
                rows = listOf {
                    SwitchRow(
                        title = stringResource(R.string.feature_recorder_assistant_skip),
                        subtitle = stringResource(R.string.feature_recorder_assistant_skip_summary),
                        checked = settings.skipContacts,
                        onCheckedChange = { on -> viewModel.update { it.copy(skipContacts = on) } },
                    )
                },
            )
            greetingSection(
                slot = GreetingSlot.Standard,
                title = resources.getString(
                    if (settings.separateUnknownGreeting) {
                        R.string.feature_recorder_assistant_greeting_known
                    } else {
                        R.string.feature_recorder_assistant_greeting
                    },
                ),
                state = state,
                actions = actions,
            )
            cardGroup(
                "unknown",
                rows = listOf {
                    SwitchRow(
                        title = stringResource(R.string.feature_recorder_assistant_unknown),
                        subtitle = stringResource(R.string.feature_recorder_assistant_unknown_summary),
                        checked = settings.separateUnknownGreeting,
                        onCheckedChange = { on -> viewModel.update { it.copy(separateUnknownGreeting = on) } },
                    )
                },
            )
            if (settings.separateUnknownGreeting) {
                greetingSection(
                    slot = GreetingSlot.Unknown,
                    title = resources.getString(R.string.feature_recorder_assistant_greeting_unknown),
                    state = state,
                    actions = actions,
                )
            }
            val recording = settings.greeting.kind == GreetingChoice.RecordedFile ||
                (settings.separateUnknownGreeting && settings.unknownGreeting.kind == GreetingChoice.RecordedFile)
            if (recording && micDenied && !viewModel.hasMicPermission()) {
                singleCard("mic-denied") {
                    Notice(
                        text = stringResource(R.string.feature_recorder_assistant_mic_denied),
                        actionLabel = if (micBlocked) {
                            stringResource(R.string.feature_recorder_assistant_open_settings)
                        } else {
                            null
                        },
                        onAction = {
                            openSettings(context.appDetailsIntent())
                        },
                    )
                }
            }
            cardGroup(
                "route",
                header = resources.getString(R.string.feature_recorder_assistant_advanced),
                rows = UplinkRoute.entries.map { route ->
                    {
                        RadioRow(
                            title = stringResource(route.label()),
                            selected = settings.uplinkRoute == route,
                            onSelect = { viewModel.update { it.copy(uplinkRoute = route) } },
                        )
                    }
                },
            )
            item(key = "route-note") {
                Text(
                    text = stringResource(R.string.feature_recorder_assistant_route_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .animateItem()
                        .padding(horizontal = ParloSpacing.textStart, vertical = 8.dp),
                )
            }
        }
        // The carrier's own voicemail stays one tap away, at the end.
        carrierSection(onOpenCarrierSettings = { openSettings(Intent(TelephonyManager.ACTION_CONFIGURE_VOICEMAIL)) })
        item(key = "bottom") { Spacer(Modifier.height(32.dp)) }
    }
    languageSlot?.let { slot ->
        VoiceLanguageSheet(
            voices = state.voices,
            selectedTag = settings.greeting(slot).languageTag,
            onSelect = { tag ->
                viewModel.update { it.withGreeting(slot) { greeting -> greeting.copy(languageTag = tag) } }
            },
            onDismiss = { languageSlot = null },
        )
    }
}

/**
 * Where voicemail meets the carrier: always shown, even with Parlo's voicemail off. For now it
 * only links to the system's carrier voicemail settings.
 */
private fun LazyListScope.carrierSection(onOpenCarrierSettings: () -> Unit) {
    cardGroup(
        "carrier",
        rows = listOf {
            val opensSystem = stringResource(R.string.feature_recorder_opens_system)
            ParloRow(
                title = stringResource(R.string.feature_recorder_carrier_voicemail),
                subtitle = stringResource(R.string.feature_recorder_carrier_voicemail_summary),
                onClick = onOpenCarrierSettings,
                modifier = Modifier.semantics(mergeDescendants = true) {
                    stateDescription = opensSystem
                },
                trailing = {
                    Icon(
                        ParloIcons.ArrowSquareOut,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
        },
    )
}

@Composable
internal fun Notice(text: String, actionLabel: String?, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (actionLabel != null) {
            ParloButton(
                text = actionLabel,
                onClick = onAction,
                style = ButtonStyle.Text,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun NotSetUpCard(onOpenRecordCalls: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.feature_recorder_assistant_needs_recorder),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            stringResource(R.string.feature_recorder_assistant_needs_recorder_summary),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ParloButton(
            text = stringResource(R.string.feature_recorder_assistant_go_record_calls),
            onClick = onOpenRecordCalls,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

private val MESSAGE_SECONDS = CallAssistantSettings.MIN_MESSAGE_SECONDS..CallAssistantSettings.MAX_MESSAGE_SECONDS

private fun UplinkRoute.label() = when (this) {
    UplinkRoute.Auto -> R.string.feature_recorder_assistant_route_auto
    UplinkRoute.InCallMusic -> R.string.feature_recorder_assistant_route_music
    UplinkRoute.CallScreening -> R.string.feature_recorder_assistant_route_screening
}
