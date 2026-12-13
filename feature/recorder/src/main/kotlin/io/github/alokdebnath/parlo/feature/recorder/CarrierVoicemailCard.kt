package io.github.alokdebnath.parlo.feature.recorder

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.recorder.CarrierAdvice
import io.github.alokdebnath.parlo.core.recorder.CarrierVoicemail
import io.github.alokdebnath.parlo.core.recorder.ForwardingState

/**
 * Tells the user whether their carrier's voicemail will answer a call before Parlo's call
 * assistant does, and offers the fix. Reading and changing the carrier's setting goes through the
 * recorder daemon, so with the recorder stopped the card offers to start it.
 *
 * Put it in a [singleCard][io.github.alokdebnath.parlo.core.designsystem.component.singleCard]
 * on the call assistant page, shown while the assistant is on. [ringSeconds] is the assistant's
 * "Ring for" value, so the advice follows the slider.
 */
@Composable
fun CarrierVoicemailCard(
    ringSeconds: Int,
    modifier: Modifier = Modifier,
    viewModel: CarrierVoicemailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    var confirmTurnOff by rememberSaveable { mutableStateOf(false) }
    val forwarding = state.forwarding
    val advice = CarrierVoicemail.advise(forwarding ?: ForwardingState.NotActive, ringSeconds)

    Column(modifier) {
        // The card changes shape with the carrier's answer; the content eases into the new one.
        AnimatedContent(
            targetState = forwarding.kind(advice),
            transitionSpec = {
                fadeIn(ParloMotion.standard()).togetherWith(fadeOut(ParloMotion.standard()))
                    .using(SizeTransform(clip = false))
            },
            label = "carrier voicemail",
            modifier = Modifier.fillMaxWidth(),
        ) { kind ->
            when (kind) {
                Kind.Checking -> Body(R.string.feature_recorder_carrier_checking)

                Kind.Unavailable -> Body(R.string.feature_recorder_carrier_unavailable) {
                    ParloButton(
                        text = stringResource(R.string.feature_recorder_carrier_check),
                        onClick = viewModel::startAndRefresh,
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Kind.Unsupported -> Body(R.string.feature_recorder_carrier_unsupported)

                Kind.Off -> Fine(R.string.feature_recorder_carrier_off)

                Kind.Fine -> Fine(
                    R.string.feature_recorder_carrier_fine,
                    (forwarding as ForwardingState.Active).timerSeconds,
                    ringSeconds,
                )

                Kind.Race -> {
                    val timer = (forwarding as ForwardingState.Active).timerSeconds
                    Body(R.string.feature_recorder_carrier_race, timer, ringSeconds) {
                        // The recommended fix comes first and filled; switching the carrier off is the quiet last resort.
                        when (advice) {
                            is CarrierAdvice.RaiseTimer -> ParloButton(
                                text = stringResource(R.string.feature_recorder_carrier_wait_longer, advice.seconds),
                                onClick = { viewModel.setTimer(advice.seconds) },
                                enabled = !state.busy,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            is CarrierAdvice.LowerRing -> ParloButton(
                                text = stringResource(R.string.feature_recorder_carrier_answer_sooner, advice.seconds),
                                onClick = { viewModel.setRingSeconds(advice.seconds) },
                                enabled = !state.busy,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            CarrierAdvice.Fine -> Unit
                        }
                        ParloButton(
                            text = stringResource(R.string.feature_recorder_carrier_turn_off),
                            onClick = { confirmTurnOff = true },
                            style = ButtonStyle.Text,
                            enabled = !state.busy,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                }
            }
        }
        if (state.failed) {
            Text(
                text = stringResource(R.string.feature_recorder_carrier_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }

    ParloDialog(
        visible = confirmTurnOff,
        onDismiss = { confirmTurnOff = false },
        title = stringResource(R.string.feature_recorder_carrier_turn_off_title),
        text = stringResource(R.string.feature_recorder_carrier_turn_off_text),
        confirmLabel = stringResource(R.string.feature_recorder_carrier_turn_off_confirm),
        destructive = true,
        onConfirm = {
            haptics.confirm()
            viewModel.turnOff()
        },
    )
}

private enum class Kind { Checking, Unavailable, Unsupported, Off, Fine, Race }

private fun ForwardingState?.kind(advice: CarrierAdvice): Kind = when (this) {
    null -> Kind.Checking
    ForwardingState.Unavailable -> Kind.Unavailable
    ForwardingState.Unsupported -> Kind.Unsupported
    ForwardingState.NotActive -> Kind.Off
    is ForwardingState.Active -> if (advice == CarrierAdvice.Fine) Kind.Fine else Kind.Race
}

/** The reassuring case: a row with a tick, in the same shape as the other rows. */
@Composable
private fun Fine(text: Int, vararg args: Any) {
    ParloRow(
        title = stringResource(R.string.feature_recorder_carrier_title),
        subtitle = stringResource(text, *args),
        leading = {
            Icon(
                imageVector = ParloIcons.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
    )
}

@Composable
private fun Body(text: Int, vararg args: Any, actions: (@Composable ColumnScope.() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.feature_recorder_carrier_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(text, *args),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actions != null) {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                actions()
            }
        }
    }
}
