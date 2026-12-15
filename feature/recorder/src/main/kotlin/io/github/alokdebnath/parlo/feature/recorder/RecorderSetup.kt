package io.github.alokdebnath.parlo.feature.recorder

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.SwitchRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.dimmed
import io.github.alokdebnath.parlo.core.designsystem.component.rememberIntentLauncher
import io.github.alokdebnath.parlo.core.designsystem.component.singleCard
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.RecorderMode
import io.github.alokdebnath.parlo.core.recorder.PairingService
import io.github.alokdebnath.parlo.core.recorder.RecorderProblem
import io.github.alokdebnath.parlo.core.recorder.RecorderRoute
import io.github.alokdebnath.parlo.core.recorder.RouteOption
import io.github.alokdebnath.parlo.core.recorder.SetupPhase
import io.github.alokdebnath.parlo.core.recorder.SetupStep
import io.github.alokdebnath.parlo.core.recorder.StepProgress
import io.github.alokdebnath.parlo.core.recorder.StepStatus
import io.github.alokdebnath.parlo.core.recorder.Unavailable
import io.github.alokdebnath.parlo.core.recorder.canRestartByItself
import io.github.alokdebnath.parlo.core.recorder.message
import io.github.alokdebnath.parlo.core.recorder.restartByItselfDefault
import io.github.alokdebnath.parlo.feature.recorder.autopair.AutoPairStatus
import io.github.alokdebnath.parlo.feature.recorder.autopair.line
import io.github.alokdebnath.parlo.feature.recorder.autopair.message as autoPairMessage

/**
 * The top of Record calls: a guide that picks the best way to start the recorder on this phone,
 * walks through that way's steps one at a time (each ticking itself off as the phone changes),
 * and ends on what to expect, including after a restart.
 */
internal fun LazyListScope.recorderSetup(state: RecordingSettingsUiState, viewModel: RecordingSettingsViewModel) {
    // The picker also opens over a working setup, when the user taps Change method.
    val phase = if (state.changingRoute) SetupPhase.ChooseRoute else state.phase
    when (phase) {
        // Not read yet: nothing rather than a guess that would jump a moment later.
        null -> Unit

        SetupPhase.ChooseRoute -> {
            item(key = "setup-choose-intro") {
                Column(
                    Modifier
                        .animateItem()
                        .fillMaxWidth()
                        .padding(horizontal = ParloSpacing.textStart)
                        .padding(top = 4.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.feature_recorder_setup_choose_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.feature_recorder_setup_choose_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            cardGroup(
                "setup-routes",
                keyedRows = state.routes.map { option ->
                    option.route to @Composable { RouteRow(option, onChoose = { viewModel.chooseRoute(option.route) }) }
                },
            )
            item(key = "setup-choose-note") {
                Text(
                    stringResource(R.string.feature_recorder_setup_choose_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .animateItem()
                        .padding(horizontal = ParloSpacing.textStart)
                        .padding(bottom = 4.dp),
                )
            }
            val current = state.recorder.route
            if (state.changingRoute && current != null) {
                item(key = "setup-choose-keep") {
                    ParloButton(
                        text = stringResource(R.string.feature_recorder_setup_keep, stringResource(current.label())),
                        onClick = viewModel::keepMethod,
                        style = ButtonStyle.Text,
                        contentPadding = QuietButtonPadding,
                        modifier = Modifier.animateItem().padding(
                            horizontal = ParloSpacing.textStart - QuietButtonInset,
                        ),
                    )
                }
            }
        }

        is SetupPhase.Steps -> singleCard("setup-steps") { StepsCard(phase, state, viewModel) }

        is SetupPhase.Ready -> singleCard("setup-ready") { ReadyCard(phase.route, state, viewModel) }
    }
}

@Composable
private fun RouteRow(option: RouteOption, onChoose: () -> Unit) {
    val title = stringResource(option.route.label())
    val reason = option.unavailable?.let { stringResource(it.reason()) }
    val subtitle = reason ?: stringResource(option.route.pro())
    val description = if (reason != null) {
        stringResource(R.string.feature_recorder_route_unavailable, title, reason)
    } else {
        null
    }
    ParloRow(
        title = title,
        modifier = Modifier
            .dimmed(option.unavailable != null)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        leading = { RouteIcon(option.route) },
        // The line under the title wraps rather than cutting off; the tag sits under it.
        subtitleContent = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    subtitle,
                    style = ParloThemeExtras.typography.listCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (option.recommended) RecommendedTag()
            }
        },
        onClick = if (option.unavailable == null) onChoose else null,
    )
}

@Composable
private fun RecommendedTag() {
    Text(
        stringResource(R.string.feature_recorder_setup_recommended),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun RouteIcon(route: RecorderRoute, modifier: Modifier = Modifier) {
    Box(
        modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            route.icon(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** The chosen way's numbered checklist, with the step to do now opened up. */
@Composable
private fun StepsCard(phase: SetupPhase.Steps, state: RecordingSettingsUiState, viewModel: RecordingSettingsViewModel) {
    val progress = phase.progress
    val done = progress.count { it.status == StepStatus.Done }
    val currentIndex = progress.indexOfFirst { it.status == StepStatus.Current }
    val haptics = rememberHaptics()
    // A step the user just finished elsewhere ticks off with a small confirming buzz.
    var lastDone by remember(phase.route) { mutableIntStateOf(done) }
    LaunchedEffect(done) {
        if (done > lastDone) haptics.confirm()
        lastDone = done
    }
    val fraction by animateFloatAsState(done.toFloat() / progress.size, ParloMotion.gentle(), label = "setup progress")
    Column(
        Modifier.fillMaxWidth().padding(20.dp).animateContentSize(ParloMotion.standard()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RouteIcon(phase.route)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(phase.route.label()),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                val caption = when {
                    state.recorder.setUp -> stringResource(R.string.feature_recorder_setup_stopped)

                    else -> stringResource(
                        R.string.feature_recorder_setup_step_of,
                        (currentIndex + 1).coerceAtLeast(1),
                        progress.size,
                    )
                }
                AnimatedContent(
                    targetState = caption,
                    transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                    label = "setup caption",
                ) { text ->
                    Text(
                        text,
                        style = ParloThemeExtras.typography.listCaption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // During a switch the way that worked keeps recording, and the user should know it.
        val previous = state.recorder.previousRoute
        if (previous != null && previous != phase.route) {
            Text(
                stringResource(
                    R.string.feature_recorder_setup_previous_still_on,
                    stringResource(previous.label()),
                    stringResource(phase.route.label()),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            drawStopIndicator = {},
        )
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            progress.forEachIndexed { index, item ->
                StepItem(index + 1, item, phase.route, state, viewModel)
            }
        }
        // The rarer action, quiet and centred under the step's own full-width action.
        ParloButton(
            text = stringResource(R.string.feature_recorder_setup_change),
            onClick = viewModel::changeMethod,
            style = ButtonStyle.Text,
            contentPadding = QuietButtonPadding,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun StepItem(
    number: Int,
    item: StepProgress,
    route: RecorderRoute,
    state: RecordingSettingsUiState,
    viewModel: RecordingSettingsViewModel,
) {
    val title = stringResource(item.step.title())
    val spoken = stringResource(
        when (item.status) {
            StepStatus.Done -> R.string.feature_recorder_setup_step_done
            StepStatus.Current -> R.string.feature_recorder_setup_step_current
            StepStatus.Upcoming -> R.string.feature_recorder_setup_step_upcoming
        },
        number,
        title,
    )
    val titleColor by animateColorAsState(
        when (item.status) {
            StepStatus.Current -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        ParloMotion.standard(),
        label = "step title",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        StepMarker(number, item.status)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                title,
                style = ParloThemeExtras.typography.listTitle,
                color = titleColor,
                // Read as one line with its number and status; announced as the guide moves on.
                modifier = Modifier
                    .padding(top = 3.dp)
                    .clearAndSetSemantics {
                        contentDescription = spoken
                        if (item.status == StepStatus.Current) liveRegion = LiveRegionMode.Polite
                    },
            )
            AnimatedVisibility(
                visible = item.status == StepStatus.Current,
                enter = fadeIn(ParloMotion.standard()) + expandVertically(ParloMotion.standard()),
                exit = fadeOut(ParloMotion.standard()) + shrinkVertically(ParloMotion.standard()),
            ) {
                StepBody(item.step, route, state, viewModel)
            }
        }
    }
}

/** A number in a ring, filled with a tick once the step is done. */
@Composable
internal fun StepMarker(number: Int, status: StepStatus) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(
        if (status == StepStatus.Done) colors.primary else colors.surfaceContainerHighest,
        ParloMotion.standard(),
        label = "marker fill",
    )
    val ring by animateColorAsState(
        if (status == StepStatus.Current) colors.primary else fill,
        ParloMotion.standard(),
        label = "marker ring",
    )
    Box(
        Modifier.size(28.dp).clip(CircleShape).background(fill).border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = status == StepStatus.Done,
            transitionSpec = {
                (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy(), initialScale = 0.6f))
                    .togetherWith(fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard()))
            },
            label = "marker",
        ) { done ->
            if (done) {
                Icon(
                    ParloIcons.Check,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Text(
                    number.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (status == StepStatus.Current) colors.primary else colors.onSurfaceVariant,
                )
            }
        }
    }
}

/** What to do for the current step: a plain explanation, what went wrong if anything, and one action. */
@Composable
private fun StepBody(
    step: SetupStep,
    route: RecorderRoute,
    state: RecordingSettingsUiState,
    viewModel: RecordingSettingsViewModel,
) {
    val context = LocalContext.current
    val open = rememberIntentLauncher()
    val facts = state.facts
    val problem = state.recorder.problem
    val wifi = facts?.wifiConnected != false
    // Parlo's pairing helper can do these: switch wireless debugging on, pair, and pair again.
    val automatic = step == SetupStep.Pair ||
        (step == SetupStep.WirelessDebugging && wifi) ||
        (step == SetupStep.StartRecorder && problem == RecorderProblem.NotAuthorised)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val explanation = when {
            step == SetupStep.WirelessDebugging && !wifi -> R.string.feature_recorder_step_wireless_no_wifi
            step == SetupStep.WirelessDebugging -> R.string.feature_recorder_step_wireless_auto_text
            step == SetupStep.Pair -> R.string.feature_recorder_step_pair_auto_text
            else -> step.explanation()
        }
        Text(
            stringResource(explanation),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (automatic) {
            AutomaticPairing(step, state, viewModel, onByHand = {
                viewModel.clearAutoPair()
                if (step ==
                    SetupStep.WirelessDebugging
                ) {
                    open(developerOptions(WIRELESS_DEBUGGING_KEY))
                } else {
                    pair(context, open)
                }
            })
            return@Column
        }
        if (step == SetupStep.RunFromComputer) ComputerCommands()
        AnimatedVisibility(
            visible = problem != null,
            enter = fadeIn(ParloMotion.standard()) + expandVertically(ParloMotion.standard()),
            exit = fadeOut(ParloMotion.standard()) + shrinkVertically(ParloMotion.standard()),
        ) {
            // Kept while it fades, so the text doesn't vanish before the space does.
            val shown = remember { mutableIntStateOf(0) }
            if (problem != null) shown.intValue = problem.message()
            ProblemNote(shown.intValue)
        }
        val busy = state.busyStep == step ||
            (step == SetupStep.StartRecorder && (state.starting || problem == null))
        val waiting = when (step) {
            SetupStep.AllowRoot -> R.string.feature_recorder_step_allow_root_waiting
            SetupStep.AllowShizuku -> R.string.feature_recorder_step_allow_shizuku_waiting
            SetupStep.RunFromComputer -> R.string.feature_recorder_step_computer_waiting
            else -> R.string.feature_recorder_step_starting
        }
        AnimatedContent(
            targetState = busy || step == SetupStep.RunFromComputer,
            transitionSpec = {
                (fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()))
                    .using(SizeTransform(clip = false))
            },
            label = "step action",
            modifier = Modifier.fillMaxWidth(),
        ) { waitingNow ->
            if (waitingNow) {
                Waiting(stringResource(waiting))
            } else {
                ParloButton(
                    text = stringResource(step.action(problem, facts?.wifiConnected != false)),
                    onClick = {
                        stepAction(step, problem, facts?.wifiConnected != false, context, open, viewModel)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * The actions of a step the pairing helper can do: "do it for me" first, the way by hand under it,
 * and while the helper works, what it is doing and Stop.
 */
@Composable
private fun AutomaticPairing(
    step: SetupStep,
    state: RecordingSettingsUiState,
    viewModel: RecordingSettingsViewModel,
    onByHand: () -> Unit,
) {
    val status = state.autoPair
    val failure = (status as? AutoPairStatus.Failed)?.reason
    // The recorder's own problem (a wrong code, say) is the more precise one.
    val note = state.recorder.problem?.message() ?: failure?.autoPairMessage()
    AnimatedVisibility(
        visible = note != null,
        enter = fadeIn(ParloMotion.standard()) + expandVertically(ParloMotion.standard()),
        exit = fadeOut(ParloMotion.standard()) + shrinkVertically(ParloMotion.standard()),
    ) {
        val shown = remember { mutableIntStateOf(0) }
        if (note != null) shown.intValue = note
        ProblemNote(shown.intValue)
    }
    AnimatedContent(
        targetState = (status as? AutoPairStatus.Running)?.stage,
        transitionSpec = {
            (fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()))
                .using(SizeTransform(clip = false))
        },
        contentKey = { it != null },
        label = "automatic pairing",
        modifier = Modifier.fillMaxWidth(),
    ) { stage ->
        if (stage != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Waiting(stringResource(stage.line())) }
                ParloButton(
                    text = stringResource(R.string.feature_recorder_autopair_stop),
                    onClick = viewModel::stopAutoPair,
                    style = ButtonStyle.Text,
                    contentPadding = QuietButtonPadding,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ParloButton(
                    text = stringResource(
                        when {
                            failure != null -> R.string.feature_recorder_setup_try_again
                            step == SetupStep.WirelessDebugging -> R.string.feature_recorder_step_wireless_auto_action
                            else -> R.string.feature_recorder_step_pair_auto_action
                        },
                    ),
                    onClick = viewModel::pairAutomatically,
                    modifier = Modifier.fillMaxWidth(),
                )
                ParloButton(
                    text = stringResource(
                        if (step == SetupStep.WirelessDebugging) {
                            R.string.feature_recorder_step_wireless_action
                        } else {
                            R.string.feature_recorder_step_pair_by_hand
                        },
                    ),
                    onClick = onByHand,
                    style = ButtonStyle.Text,
                    contentPadding = QuietButtonPadding,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

@Composable
private fun ProblemNote(message: Int) {
    if (message == 0) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(12.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(
            ParloIcons.WarningCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(20.dp),
        )
        Text(
            stringResource(message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

@Composable
private fun Waiting(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Recording works: what that means, what a restart will need, and the quiet ways out. */
@Composable
private fun ReadyCard(route: RecorderRoute, state: RecordingSettingsUiState, viewModel: RecordingSettingsViewModel) {
    val open = rememberIntentLauncher()
    val usbNeeded = (route == RecorderRoute.Computer || route == RecorderRoute.WirelessDebugging) &&
        state.settings.mode == RecorderMode.KeepRunning &&
        state.facts?.usbDebuggingOn == false
    Column(
        Modifier.fillMaxWidth().padding(20.dp).animateContentSize(ParloMotion.standard()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    ParloIcons.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.feature_recorder_ready_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
                )
                Text(
                    stringResource(route.label()),
                    style = ParloThemeExtras.typography.listCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            stringResource(R.string.feature_recorder_record_running_summary),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            stringResource(R.string.feature_recorder_ready_restart),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
        )
        Text(
            stringResource(route.afterRestart(state.settings.mode, state.recorder.selfRecovers)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (route.canRestartByItself()) {
            val paired = state.facts?.paired == true
            SwitchRow(
                title = stringResource(R.string.feature_recorder_restart_by_itself),
                subtitle = stringResource(
                    if (paired) {
                        R.string.feature_recorder_restart_by_itself_summary
                    } else {
                        R.string.feature_recorder_restart_by_itself_needs_pairing
                    },
                ),
                checked = (state.settings.restartByItself ?: restartByItselfDefault(route)) && paired,
                onCheckedChange = { on -> viewModel.update { it.copy(restartByItself = on) } },
                enabled = paired,
            )
        }
        AnimatedVisibility(
            visible = usbNeeded,
            enter = fadeIn(ParloMotion.standard()) + expandVertically(ParloMotion.standard()),
            exit = fadeOut(ParloMotion.standard()) + shrinkVertically(ParloMotion.standard()),
        ) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ProblemNote(R.string.feature_recorder_ready_usb_off)
                ParloButton(
                    text = stringResource(R.string.feature_recorder_step_usb_action),
                    onClick = { open(developerOptions(USB_DEBUGGING_KEY)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        // The rarer action, quiet: centred under a main action, else in line with the text.
        ParloButton(
            text = stringResource(R.string.feature_recorder_setup_change),
            onClick = viewModel::changeMethod,
            style = ButtonStyle.Text,
            contentPadding = QuietButtonPadding,
            modifier = if (usbNeeded) {
                Modifier.align(Alignment.CenterHorizontally)
            } else {
                Modifier.offset(x = -QuietButtonInset)
            },
        )
    }
}

/** How far a quiet button's text sits in from its edge, to line it up with text above. */
private val QuietButtonInset = 14.dp

private fun stepAction(
    step: SetupStep,
    problem: RecorderProblem?,
    wifi: Boolean,
    context: Context,
    open: (Intent) -> Unit,
    viewModel: RecordingSettingsViewModel,
) {
    when (step) {
        SetupStep.AllowRoot -> viewModel.runStep(step)

        SetupStep.InstallShizuku -> getShizuku(open)

        SetupStep.StartShizuku -> openShizuku(context, open)

        SetupStep.AllowShizuku ->
            if (problem == RecorderProblem.ShizukuDeniedForGood) openShizuku(context, open) else viewModel.runStep(step)

        SetupStep.DeveloperOptions -> open(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))

        SetupStep.WirelessDebugging ->
            if (wifi) open(developerOptions(WIRELESS_DEBUGGING_KEY)) else open(Intent(Settings.Panel.ACTION_WIFI))

        SetupStep.Pair -> pair(context, open)

        SetupStep.UsbDebugging -> open(developerOptions(USB_DEBUGGING_KEY))

        SetupStep.RunFromComputer -> Unit

        SetupStep.StartRecorder -> when (problem) {
            // Wireless debugging forgot Parlo (its paired devices were cleared): pair again.
            RecorderProblem.NotAuthorised -> pair(context, open)

            null -> viewModel.runStep(step)

            else -> viewModel.retry()
        }
    }
}

/** The code is typed into Parlo's notification, over the system's pairing dialog. */
internal fun pair(context: Context, open: (Intent) -> Unit) {
    PairingService.start(context)
    open(developerOptions(WIRELESS_DEBUGGING_KEY))
}

private fun openShizuku(context: Context, open: (Intent) -> Unit) {
    val launch = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
    if (launch != null) open(launch) else getShizuku(open)
}

/**
 * Shizuku-Next's latest release, a maintained fork of Shizuku with the same package and API, which
 * can start itself on boot. Any Shizuku already installed is used as it is.
 */
private fun getShizuku(open: (Intent) -> Unit) {
    open(Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_NEXT_RELEASES_URL)))
}

/** Developer options, scrolled to and highlighting the setting [key]. */
private fun developerOptions(key: String): Intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
    .putExtra(FRAGMENT_ARGS_KEY, key)
    .putExtra(SHOW_FRAGMENT_ARGS, Bundle().apply { putString(FRAGMENT_ARGS_KEY, key) })

private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
private const val SHIZUKU_NEXT_RELEASES_URL = "https://github.com/rushiranpise/Shizuku-Next/releases/latest"
private const val FRAGMENT_ARGS_KEY = ":settings:fragment_args_key"
private const val SHOW_FRAGMENT_ARGS = ":settings:show_fragment_args"
private const val WIRELESS_DEBUGGING_KEY = "toggle_adb_wireless"
private const val USB_DEBUGGING_KEY = "enable_adb"

private fun RecorderRoute.label() = when (this) {
    RecorderRoute.Root -> R.string.feature_recorder_route_root
    RecorderRoute.Shizuku -> R.string.feature_recorder_route_shizuku
    RecorderRoute.WirelessDebugging -> R.string.feature_recorder_route_wireless
    RecorderRoute.Computer -> R.string.feature_recorder_route_computer
}

private fun RecorderRoute.pro() = when (this) {
    RecorderRoute.Root -> R.string.feature_recorder_route_root_pro
    RecorderRoute.Shizuku -> R.string.feature_recorder_route_shizuku_pro
    RecorderRoute.WirelessDebugging -> R.string.feature_recorder_route_wireless_pro
    RecorderRoute.Computer -> R.string.feature_recorder_route_computer_pro
}

private fun RecorderRoute.icon(): ImageVector = when (this) {
    RecorderRoute.Root -> ParloIcons.ShieldKeyhole
    RecorderRoute.Shizuku -> ParloIcons.Bolt
    RecorderRoute.WirelessDebugging -> ParloIcons.WifiRouter
    RecorderRoute.Computer -> ParloIcons.Laptop
}

private fun RecorderRoute.afterRestart(mode: RecorderMode, selfRecovers: Boolean) = when {
    // Paired and allowed to switch wireless debugging on: nothing to do, on Wi-Fi.
    selfRecovers && (this == RecorderRoute.WirelessDebugging || this == RecorderRoute.Computer) ->
        R.string.feature_recorder_ready_restart_by_itself

    else -> afterRestartByHand(mode)
}

private fun RecorderRoute.afterRestartByHand(mode: RecorderMode) = when (this) {
    RecorderRoute.Root -> R.string.feature_recorder_ready_restart_root

    RecorderRoute.Shizuku -> R.string.feature_recorder_ready_restart_shizuku

    RecorderRoute.WirelessDebugging -> if (mode == RecorderMode.PerCall) {
        R.string.feature_recorder_ready_restart_wireless_per_call
    } else {
        R.string.feature_recorder_ready_restart_wireless
    }

    RecorderRoute.Computer -> R.string.feature_recorder_ready_restart_computer
}

private fun Unavailable.reason() = when (this) {
    Unavailable.NoRoot -> R.string.feature_recorder_route_no_root
    Unavailable.AndroidTooOld -> R.string.feature_recorder_route_android_too_old
    Unavailable.ShizukuTooOld -> R.string.feature_recorder_route_shizuku_too_old
}

private fun SetupStep.title() = when (this) {
    SetupStep.AllowRoot -> R.string.feature_recorder_step_allow_root
    SetupStep.InstallShizuku -> R.string.feature_recorder_step_install_shizuku
    SetupStep.StartShizuku -> R.string.feature_recorder_step_start_shizuku
    SetupStep.AllowShizuku -> R.string.feature_recorder_step_allow_shizuku
    SetupStep.DeveloperOptions -> R.string.feature_recorder_step_developer
    SetupStep.WirelessDebugging -> R.string.feature_recorder_step_wireless
    SetupStep.Pair -> R.string.feature_recorder_step_pair
    SetupStep.UsbDebugging -> R.string.feature_recorder_step_usb
    SetupStep.RunFromComputer -> R.string.feature_recorder_step_computer
    SetupStep.StartRecorder -> R.string.feature_recorder_step_start
}

private fun SetupStep.explanation() = when (this) {
    SetupStep.AllowRoot -> R.string.feature_recorder_step_allow_root_text
    SetupStep.InstallShizuku -> R.string.feature_recorder_step_install_shizuku_text
    SetupStep.StartShizuku -> R.string.feature_recorder_step_start_shizuku_text
    SetupStep.AllowShizuku -> R.string.feature_recorder_step_allow_shizuku_text
    SetupStep.DeveloperOptions -> R.string.feature_recorder_step_developer_text
    SetupStep.WirelessDebugging -> R.string.feature_recorder_step_wireless_text
    SetupStep.Pair -> R.string.feature_recorder_step_pair_text
    SetupStep.UsbDebugging -> R.string.feature_recorder_step_usb_text
    SetupStep.RunFromComputer -> R.string.feature_recorder_step_computer_text
    SetupStep.StartRecorder -> R.string.feature_recorder_step_start_text
}

/** The step's main button; after a failure, the same action reads as a retry. */
private fun SetupStep.action(problem: RecorderProblem?, wifi: Boolean) = when (this) {
    SetupStep.AllowRoot ->
        if (problem !=
            null
        ) {
            R.string.feature_recorder_setup_try_again
        } else {
            R.string.feature_recorder_step_allow_root_action
        }

    SetupStep.InstallShizuku -> R.string.feature_recorder_step_install_shizuku_action

    SetupStep.StartShizuku -> R.string.feature_recorder_step_start_shizuku_action

    SetupStep.AllowShizuku -> when (problem) {
        RecorderProblem.ShizukuDeniedForGood -> R.string.feature_recorder_step_start_shizuku_action
        null -> R.string.feature_recorder_step_allow_shizuku_action
        else -> R.string.feature_recorder_setup_try_again
    }

    SetupStep.DeveloperOptions -> R.string.feature_recorder_step_developer_action

    SetupStep.WirelessDebugging ->
        if (wifi) R.string.feature_recorder_step_wireless_action else R.string.feature_recorder_step_wifi_action

    SetupStep.Pair -> R.string.feature_recorder_step_pair_action

    SetupStep.UsbDebugging -> R.string.feature_recorder_step_usb_action

    SetupStep.RunFromComputer -> R.string.feature_recorder_step_computer_waiting

    SetupStep.StartRecorder -> when (problem) {
        RecorderProblem.NotAuthorised -> R.string.feature_recorder_step_pair_action
        null -> R.string.feature_recorder_record_start
        else -> R.string.feature_recorder_setup_try_again
    }
}
