package io.github.alokdebnath.parlo.feature.recorder

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloSheet
import io.github.alokdebnath.parlo.core.designsystem.component.rememberIntentLauncher
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.recorder.StepStatus
import io.github.alokdebnath.parlo.feature.recorder.autopair.AllowRestrictedMock
import io.github.alokdebnath.parlo.feature.recorder.autopair.RestrictedMessageMock
import io.github.alokdebnath.parlo.feature.recorder.autopair.RestrictedSettings
import io.github.alokdebnath.parlo.feature.recorder.autopair.TurnOnHelperMock

/**
 * How to switch Parlo's pairing helper on, as a bottom sheet: what it is and what it can see,
 * then one step at a time, each with a moving picture of the system screen and a button that
 * opens it. When Android may block the helper (Parlo was installed from a file), the steps start
 * with "Allow restricted settings", which Android only offers after one blocked try. The sheet
 * closes by itself once the helper is on, and pairing starts.
 */
@Composable
internal fun HelperGuideSheet(guide: HelperGuide, viewModel: RecordingSettingsViewModel, onPairByHand: () -> Unit) {
    val open = rememberIntentLauncher()
    val context = LocalContext.current
    ParloSheet(onDismiss = viewModel::closeHelperGuide) { close ->
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        ParloIcons.WifiRouter,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    stringResource(R.string.feature_recorder_helper_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
            }
            Text(
                stringResource(R.string.feature_recorder_helper_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (guide.restricted != RestrictedSettings.Free) {
                Text(
                    stringResource(R.string.feature_recorder_helper_restricted_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val currentIndex = guide.steps.indexOf(guide.current)
                guide.steps.forEachIndexed { index, step ->
                    val status = when {
                        index < currentIndex -> StepStatus.Done
                        index == currentIndex -> StepStatus.Current
                        else -> StepStatus.Upcoming
                    }
                    HelperStepItem(
                        number = index + 1,
                        numbered = guide.steps.size > 1,
                        step = step,
                        status = status,
                        onPick = { viewModel.showHelperStep(step) },
                        onOpen = {
                            viewModel.leavingFor(step)
                            open(
                                when (step) {
                                    HelperStep.AllowRestricted -> Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null),
                                    )

                                    else -> accessibilitySettings(viewModel.helperComponent)
                                },
                            )
                        },
                    )
                }
            }
            ParloButton(
                text = stringResource(R.string.feature_recorder_helper_by_hand),
                onClick = { close { onPairByHand() } },
                style = ButtonStyle.Text,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
        Box(Modifier.navigationBarsPadding().padding(bottom = 8.dp))
    }
}

@Composable
private fun HelperStepItem(
    number: Int,
    numbered: Boolean,
    step: HelperStep,
    status: StepStatus,
    onPick: () -> Unit,
    onOpen: () -> Unit,
) {
    val current = status == StepStatus.Current
    val titleColor by animateColorAsState(
        if (current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        ParloMotion.standard(),
        label = "helper step title",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (numbered) StepMarker(number, status)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(step.title()),
                style = ParloThemeExtras.typography.listTitle,
                color = titleColor,
                modifier = Modifier
                    .padding(top = if (numbered) 3.dp else 0.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .pressable(onClick = if (current) null else onPick),
            )
            AnimatedVisibility(
                visible = current,
                enter = fadeIn(ParloMotion.standard()) + expandVertically(ParloMotion.standard()),
                exit = fadeOut(ParloMotion.standard()) + shrinkVertically(ParloMotion.standard()),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        stringResource(step.text()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    when (step) {
                        HelperStep.TryOnce -> RestrictedMessageMock()
                        HelperStep.AllowRestricted -> AllowRestrictedMock()
                        HelperStep.TurnOn -> TurnOnHelperMock()
                    }
                    ParloButton(
                        text = stringResource(step.action()),
                        onClick = onOpen,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** Accessibility, scrolled to and highlighting Parlo's helper where Settings supports it. */
private fun accessibilitySettings(component: String): Intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    .putExtra(FRAGMENT_ARGS_KEY, component)
    .putExtra(SHOW_FRAGMENT_ARGS, Bundle().apply { putString(FRAGMENT_ARGS_KEY, component) })

private const val FRAGMENT_ARGS_KEY = ":settings:fragment_args_key"
private const val SHOW_FRAGMENT_ARGS = ":settings:show_fragment_args"

private fun HelperStep.title() = when (this) {
    HelperStep.TryOnce -> R.string.feature_recorder_helper_try
    HelperStep.AllowRestricted -> R.string.feature_recorder_helper_allow
    HelperStep.TurnOn -> R.string.feature_recorder_helper_turn_on
}

private fun HelperStep.text() = when (this) {
    HelperStep.TryOnce -> R.string.feature_recorder_helper_try_text
    HelperStep.AllowRestricted -> R.string.feature_recorder_helper_allow_text
    HelperStep.TurnOn -> R.string.feature_recorder_helper_turn_on_text
}

private fun HelperStep.action() = when (this) {
    HelperStep.AllowRestricted -> R.string.feature_recorder_helper_open_app_info
    else -> R.string.feature_recorder_helper_open_accessibility
}
