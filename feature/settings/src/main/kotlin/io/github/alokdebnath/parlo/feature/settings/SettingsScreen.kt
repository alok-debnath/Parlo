package io.github.alokdebnath.parlo.feature.settings

import android.content.Intent
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.telecom.DialerRole

/** Settings, grouped as One UI's call settings are. */
@Composable
fun SettingsScreen(navigator: SettingsNavigator, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        viewModel.refreshRole()
        onPauseOrDispose {}
    }
    val roleRequest =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { viewModel.refreshRole() }

    LargeHeaderList(
        title = stringResource(R.string.feature_settings_title),
        navigationIcon = { BackButton(navigator::back) },
    ) {
        if (!state.isDefaultDialer) {
            cardGroup(
                "default",
                rows = listOf {
                    ParloRow(
                        title = stringResource(R.string.feature_settings_default_app),
                        subtitle = stringResource(R.string.feature_settings_default_app_not_held),
                        trailing = {
                            Button(onClick = { DialerRole.requestIntent(context)?.let(roleRequest::launch) }) {
                                Text(stringResource(R.string.feature_settings_default_app_action))
                            }
                        },
                    )
                },
            )
        }
        cardGroup(
            "calls",
            rows = listOfNotNull<@Composable () -> Unit>(
                { Link(R.string.feature_settings_block_numbers) { navigator.open(SettingsPage.BlockNumbers) } },
                if (navigator.recordingAvailable) {
                    {
                        Link(
                            R.string.feature_settings_record_calls,
                            R.string.feature_settings_record_calls_summary,
                            navigator::openRecordingSettings,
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
                { Link(R.string.feature_settings_call_display) { navigator.open(SettingsPage.CallDisplay) } },
                { Link(R.string.feature_settings_call_alerts) { navigator.open(SettingsPage.CallAlerts) } },
                { Link(R.string.feature_settings_answering) { navigator.open(SettingsPage.Answering) } },
                { Link(R.string.feature_settings_quick_decline) { navigator.open(SettingsPage.QuickDecline) } },
            ),
        )
        cardGroup(
            "network",
            rows = listOf(
                {
                    Link(R.string.feature_settings_voicemail) {
                        runCatching { context.startActivity(Intent(TelephonyManager.ACTION_CONFIGURE_VOICEMAIL)) }
                    }
                },
                {
                    Link(R.string.feature_settings_supplementary, R.string.feature_settings_supplementary_summary) {
                        runCatching { context.startActivity(Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS)) }
                    }
                },
            ),
        )
        cardGroup(
            "app",
            rows = listOf(
                { Link(R.string.feature_settings_contacts) { navigator.open(SettingsPage.Contacts) } },
                { Link(R.string.feature_settings_appearance) { navigator.open(SettingsPage.Appearance) } },
                { Link(R.string.feature_settings_backup) { navigator.open(SettingsPage.Backup) } },
                { Link(R.string.feature_settings_about) { navigator.open(SettingsPage.About) } },
            ),
        )
        item(key = "bottom") { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
internal fun Link(title: Int, subtitle: Int? = null, onClick: () -> Unit) {
    ParloRow(
        title = stringResource(title),
        subtitle = subtitle?.let { stringResource(it) },
        onClick = onClick,
    )
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.feature_settings_back))
    }
}
