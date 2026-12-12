package io.github.alokdebnath.parlo.feature.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.icu.text.ListFormatter
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.component.skeletonCard
import io.github.alokdebnath.parlo.core.model.AppearanceSettings
import io.github.alokdebnath.parlo.core.model.CallDisplay
import io.github.alokdebnath.parlo.core.model.CallSettings
import io.github.alokdebnath.parlo.core.model.DarkMode
import io.github.alokdebnath.parlo.core.model.ThemeStyle
import io.github.alokdebnath.parlo.core.telecom.DialerRole

/** Settings, grouped as One UI's call settings are. */
@Composable
fun SettingsScreen(navigator: SettingsNavigator, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val open = rememberIntentLauncher()
    LifecycleResumeEffect(Unit) {
        viewModel.refreshRole()
        onPauseOrDispose {}
    }
    val requestRole = rememberRoleRequest(viewModel)

    LargeHeaderList(
        title = stringResource(R.string.feature_settings_title),
        navigationIcon = { BackButton(navigator::back) },
    ) {
        defaultAppCard(
            held = state.isDefaultDialer,
            subtitle = R.string.feature_settings_default_app_not_held,
            onRequest = requestRole,
        )
        if (!state.loaded) {
            skeletonCard("loading")
        } else {
            cardGroup(
                "calls",
                rows = listOfNotNull<@Composable () -> Unit>(
                    {
                        Link(R.string.feature_settings_block_numbers, value = blockedValue(state)) {
                            navigator.open(SettingsPage.BlockNumbers)
                        }
                    },
                    if (navigator.recordingAvailable) {
                        {
                            Link(
                                R.string.feature_settings_record_calls,
                                R.string.feature_settings_record_calls_summary,
                                onClick = navigator::openRecordingSettings,
                            )
                        }
                    } else {
                        null
                    },
                ),
            )
            cardGroup(
                "display",
                rows = listOf(
                    {
                        Link(R.string.feature_settings_call_display, value = callDisplayValue(state.call)) {
                            navigator.open(SettingsPage.CallDisplay)
                        }
                    },
                    { Link(R.string.feature_settings_call_alerts) { navigator.open(SettingsPage.CallAlerts) } },
                    {
                        Link(R.string.feature_settings_answering, value = answeringValue(state.call)) {
                            navigator.open(SettingsPage.Answering)
                        }
                    },
                    {
                        Link(R.string.feature_settings_quick_decline, value = quickDeclineValue(state.call)) {
                            navigator.open(SettingsPage.QuickDecline)
                        }
                    },
                ),
            )
            cardGroup(
                "network",
                rows = listOf(
                    {
                        Link(R.string.feature_settings_voicemail, external = true) {
                            open(Intent(TelephonyManager.ACTION_CONFIGURE_VOICEMAIL))
                        }
                    },
                    {
                        Link(
                            R.string.feature_settings_supplementary,
                            R.string.feature_settings_supplementary_summary,
                            external = true,
                        ) {
                            open(Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS))
                        }
                    },
                ),
            )
            cardGroup(
                "app",
                rows = listOf(
                    {
                        Link(R.string.feature_settings_contacts, value = contactsValue(state)) {
                            navigator.open(SettingsPage.Contacts)
                        }
                    },
                    {
                        Link(R.string.feature_settings_appearance, value = appearanceValue(state.appearance)) {
                            navigator.open(SettingsPage.Appearance)
                        }
                    },
                    { Link(R.string.feature_settings_backup) { navigator.open(SettingsPage.Backup) } },
                    { Link(R.string.feature_settings_about) { navigator.open(SettingsPage.About) } },
                ),
            )
        }
        item(key = "bottom") { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
internal fun Link(
    title: Int,
    subtitle: Int? = null,
    value: String? = null,
    /** True for a row that leaves Parlo for a system screen: it gets an "opens elsewhere" icon. */
    external: Boolean = false,
    onClick: () -> Unit,
) {
    val opensSystem = stringResource(R.string.feature_settings_opens_system)
    ParloRow(
        title = stringResource(title),
        modifier = if (external) {
            // Merged into the row, so TalkBack reads that it leaves Parlo.
            Modifier.semantics(mergeDescendants = true) { stateDescription = opensSystem }
        } else {
            Modifier
        },
        subtitle = subtitle?.let { stringResource(it) },
        value = value,
        onClick = onClick,
        trailing = if (external) {
            {
                Icon(
                    Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            null
        },
    )
}

@Composable
private fun blockedValue(state: SettingsUiState): String {
    val count = state.blocked.size
    val filters = state.call.blockUnknown || state.call.blockHidden
    return when {
        count > 0 -> pluralStringResource(R.plurals.feature_settings_blocked_count, count, count)
        filters -> stringResource(R.string.feature_settings_value_on)
        else -> stringResource(R.string.feature_settings_value_off)
    }
}

@Composable
private fun callDisplayValue(call: CallSettings): String {
    val display = stringResource(
        call.callDisplay.label(),
    )
    return stringResource(R.string.feature_settings_value_pair, display, stringResource(call.callStyle.label()))
}

@Composable
private fun answeringValue(call: CallSettings): String {
    val on = buildList {
        if (call.volumeUpAnswers) add(stringResource(R.string.feature_settings_answering_volume))
        if (call.autoAnswerOnHeadset) add(stringResource(R.string.feature_settings_answering_auto))
        if (call.proximityScreenOff) add(stringResource(R.string.feature_settings_answering_proximity))
    }
    val formatter = remember { ListFormatter.getInstance() }
    return if (on.isEmpty()) stringResource(R.string.feature_settings_value_off) else formatter.format(on)
}

@Composable
private fun quickDeclineValue(call: CallSettings): String {
    val count = call.quickDeclineMessages.size
    return pluralStringResource(R.plurals.feature_settings_message_count, count, count)
}

@Composable
private fun contactsValue(state: SettingsUiState): String? {
    val total = state.sources.size
    if (total < 2) return null
    val shown = state.sources.count { it.account.key !in state.contacts.hiddenAccounts }
    return if (shown == total) {
        stringResource(R.string.feature_settings_contacts_all)
    } else {
        stringResource(R.string.feature_settings_contacts_some, shown, total)
    }
}

@Composable
private fun appearanceValue(appearance: AppearanceSettings): String {
    val theme = stringResource(
        pick(
            appearance.themeStyle == ThemeStyle.Classic,
            R.string.feature_settings_theme_classic,
            R.string.feature_settings_theme_adaptive,
        ),
    )
    val dark = stringResource(
        when (appearance.darkMode) {
            DarkMode.System -> R.string.feature_settings_dark_system
            DarkMode.Light -> R.string.feature_settings_dark_light
            DarkMode.Dark -> R.string.feature_settings_dark_dark
        },
    )
    return stringResource(R.string.feature_settings_value_pair, theme, dark)
}

/** Asks for the default phone app role; the screen re-reads the role when the system dialog closes. */
@Composable
internal fun rememberRoleRequest(viewModel: SettingsViewModel): () -> Unit {
    val context = LocalContext.current
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { viewModel.refreshRole() }
    return { DialerRole.requestIntent(context)?.let(launcher::launch) }
}

/** A card asking to make Parlo the default phone app; it eases in and out as the role is lost or gained. */
internal fun LazyListScope.defaultAppCard(held: Boolean, subtitle: Int, onRequest: () -> Unit) {
    if (held) return
    cardGroup(
        "default",
        rows = listOf {
            ParloRow(
                title = stringResource(R.string.feature_settings_default_app),
                subtitle = stringResource(subtitle),
                trailing = {
                    ParloButton(
                        text = stringResource(R.string.feature_settings_default_app_action),
                        onClick = onRequest,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    )
                },
            )
        },
    )
}

/** Opens a system screen, or tells the user this phone has no such screen. */
@Composable
internal fun rememberIntentLauncher(): (Intent) -> Unit {
    val context = LocalContext.current
    val messenger = rememberMessenger()
    val unavailable = stringResource(R.string.feature_settings_not_available)
    return remember(context, messenger, unavailable) {
        { intent ->
            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                messenger.show(unavailable)
            } catch (_: SecurityException) {
                messenger.show(unavailable)
            }
        }
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    ParloIconButton(
        icon = Icons.AutoMirrored.Filled.ArrowBack,
        contentDescription = stringResource(R.string.feature_settings_back),
        onClick = onBack,
    )
}
