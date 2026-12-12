package io.github.alokdebnath.parlo.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.telecom.DialerRole
import kotlinx.serialization.Serializable

@Serializable
data object SettingsKey : NavKey

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var isDefault by remember { mutableStateOf(DialerRole.isHeld(context)) }
    LifecycleResumeEffect(Unit) {
        isDefault = DialerRole.isHeld(context)
        onPauseOrDispose {}
    }
    val roleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = DialerRole.isHeld(context)
    }

    Column(modifier.fillMaxSize()) {
        ListItem(
            supportingContent = {
                Text(
                    stringResource(
                        if (isDefault) {
                            R.string.feature_settings_default_app_held
                        } else {
                            R.string.feature_settings_default_app_not_held
                        },
                    ),
                )
            },
            trailingContent = if (isDefault) {
                null
            } else {
                {
                    Button(onClick = { DialerRole.requestIntent(context)?.let(roleRequest::launch) }) {
                        Text(stringResource(R.string.feature_settings_default_app_action))
                    }
                }
            },
        ) {
            Text(stringResource(R.string.feature_settings_default_app))
        }
        ListItem(supportingContent = { Text(stringResource(R.string.feature_settings_recording_not_set_up)) }) {
            Text(stringResource(R.string.feature_settings_recording))
        }
    }
}
