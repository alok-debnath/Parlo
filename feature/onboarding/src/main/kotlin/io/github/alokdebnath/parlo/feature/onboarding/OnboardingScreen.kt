package io.github.alokdebnath.parlo.feature.onboarding

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.AppIconChoice
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.LauncherIconImage
import io.github.alokdebnath.parlo.core.designsystem.component.LauncherNamesChoice
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ReportContentReady
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import io.github.alokdebnath.parlo.core.messaging.SmsRole
import io.github.alokdebnath.parlo.core.telecom.DialerRole

/**
 * The first-run setup: a few calm pages, each with one main action and a quiet way past it, and
 * a progress line at the top. Back goes to the previous page. [offerRecording] adds the last page,
 * about call recording, in builds that can record. [onFinished] is called once, with whether the
 * user asked to set up call recording now.
 */
@Composable
fun OnboardingScreen(
    offerRecording: Boolean,
    onFinished: (setUpRecording: Boolean) -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReportContentReady(true)
    val steps = remember(offerRecording) { setupSteps(offerRecording) }
    val index = state.stepIndex.coerceIn(0, steps.lastIndex)
    val context = LocalContext.current

    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    BackHandler(enabled = index > 0) { viewModel.goTo(index - 1) }

    val finish = { setUpRecording: Boolean ->
        viewModel.finish()
        onFinished(setUpRecording)
    }
    val next = { if (index == steps.lastIndex) finish(false) else viewModel.goTo(index + 1) }
    val roleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.onRoleResult(steps)
    }
    val smsRoleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.onSmsRoleResult(steps)
    }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.onPermissionsResult(steps)
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp)) {
                // Named in full: inside a Box, not the Row or Column scope's own variant.
                androidx.compose.animation.AnimatedVisibility(
                    visible = index > 0,
                    modifier = Modifier.align(Alignment.CenterStart),
                    enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard(), initialScale = 0.8f),
                    exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.8f),
                ) {
                    ParloBackButton(onBack = { viewModel.goTo(index - 1) })
                }
                StepProgress(index, steps.size, Modifier.align(Alignment.Center))
            }
            AnimatedContent(
                targetState = steps[index],
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val shift = { width: Int -> if (forward) width / 4 else -width / 4 }
                    val enter = slideInHorizontally(ParloMotion.screen, shift)
                    val exit = slideOutHorizontally(ParloMotion.screen) { -shift(it) }
                    (enter + fadeIn(ParloMotion.gentle())) togetherWith (exit + fadeOut(ParloMotion.gentle())) using
                        SizeTransform(clip = false)
                },
                modifier = Modifier.weight(1f),
                label = "setup page",
            ) { step ->
                val last = step == steps.last()
                when (step) {
                    SetupStep.Welcome -> SetupPage(
                        icon = null,
                        art = {
                            // The icon in use is read in a moment; a different one fades in.
                            Crossfade(state.look.icon, animationSpec = ParloMotion.standard(), label = "app icon") {
                                LauncherIconImage(it, Modifier.size(104.dp).clip(RoundedCornerShape(30.dp)))
                            }
                        },
                        title = stringResource(R.string.feature_onboarding_welcome_title),
                        body = stringResource(R.string.feature_onboarding_welcome_body),
                        main = stringResource(R.string.feature_onboarding_get_started),
                        onMain = next,
                        quiet = stringResource(R.string.feature_onboarding_skip_setup),
                        onQuiet = { finish(false) },
                    )

                    SetupStep.PhoneApp -> {
                        val done = state.isDefaultDialer
                        val request = remember(context) { DialerRole.requestIntent(context) }
                        SetupPage(
                            icon = ParloIcons.Phone,
                            done = done,
                            title = stringResource(
                                pick(
                                    done,
                                    R.string.feature_onboarding_role_done,
                                    R.string.feature_onboarding_role_title,
                                ),
                            ),
                            body = stringResource(
                                pick(
                                    done,
                                    R.string.feature_onboarding_role_done_body,
                                    R.string.feature_onboarding_role_body,
                                ),
                            ),
                            main = stringResource(
                                if (done || request == null) {
                                    R.string.feature_onboarding_next
                                } else {
                                    R.string.feature_onboarding_role_action
                                },
                            ),
                            onMain = { if (done || request == null) next() else roleRequest.launch(request) },
                            quiet = if (done) null else stringResource(R.string.feature_onboarding_not_now),
                            onQuiet = next,
                        )
                    }

                    SetupStep.MessagesApp -> {
                        val done = state.isDefaultSms
                        val request = remember(context) { SmsRole.requestIntent(context) }
                        SetupPage(
                            icon = ParloIcons.ChatCircleDots,
                            done = done,
                            title = stringResource(
                                pick(
                                    done,
                                    R.string.feature_onboarding_messages_done,
                                    R.string.feature_onboarding_messages_title,
                                ),
                            ),
                            body = stringResource(
                                pick(
                                    done,
                                    R.string.feature_onboarding_messages_done_body,
                                    R.string.feature_onboarding_messages_body,
                                ),
                            ),
                            main = stringResource(
                                if (done ||
                                    request == null
                                ) {
                                    R.string.feature_onboarding_next
                                } else {
                                    R.string.feature_onboarding_messages_action
                                },
                            ),
                            onMain = { if (done || request == null) next() else smsRoleRequest.launch(request) },
                            quiet = if (done) null else stringResource(R.string.feature_onboarding_not_now),
                            onQuiet = next,
                        )
                    }

                    SetupStep.Permissions -> {
                        val all = state.allGranted
                        val asked = state.askedPermissions && !all
                        SetupPage(
                            icon = ParloIcons.ShieldKeyhole,
                            done = all,
                            title = stringResource(R.string.feature_onboarding_permissions_title),
                            body = stringResource(R.string.feature_onboarding_permissions_body),
                            main = stringResource(
                                when {
                                    all -> R.string.feature_onboarding_next
                                    asked -> R.string.feature_onboarding_continue
                                    else -> R.string.feature_onboarding_permissions_action
                                },
                            ),
                            onMain = {
                                if (all || asked) {
                                    next()
                                } else {
                                    val missing = SetupPermission.on(Build.VERSION.SDK_INT)
                                        .filter { it !in state.granted }
                                        .flatMap { it.permissions }
                                    permissionRequest.launch(missing.toTypedArray())
                                }
                            },
                            quiet = when {
                                all -> null
                                asked -> stringResource(R.string.feature_onboarding_open_app_settings)
                                else -> stringResource(R.string.feature_onboarding_not_now)
                            },
                            onQuiet = {
                                if (asked) {
                                    // Android stops asking after two refusals; from here only its settings can allow.
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null),
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                } else {
                                    next()
                                }
                            },
                        ) {
                            PermissionList(state.granted)
                            AnimatedVisibility(
                                visible = asked,
                                enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
                                exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
                            ) {
                                Text(
                                    stringResource(R.string.feature_onboarding_permissions_refused),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }

                    SetupStep.Look -> SetupPage(
                        icon = null,
                        title = stringResource(R.string.feature_onboarding_look_title),
                        body = stringResource(R.string.feature_onboarding_look_body),
                        main = stringResource(
                            pick(last, R.string.feature_onboarding_done, R.string.feature_onboarding_next),
                        ),
                        onMain = next,
                    ) {
                        Spacer(Modifier.height(8.dp))
                        AppIconChoice(
                            selected = state.look.icon,
                            onSelect = { icon -> viewModel.selectLook { it.copy(icon = icon) } },
                        )
                        Spacer(Modifier.height(8.dp))
                        LauncherNamesChoice(
                            selected = state.look.names,
                            onSelect = { names -> viewModel.selectLook { it.copy(names = names) } },
                            icon = state.look.icon,
                        )
                    }

                    SetupStep.Recording -> SetupPage(
                        icon = ParloIcons.Record,
                        title = stringResource(R.string.feature_onboarding_recording_title),
                        body = stringResource(R.string.feature_onboarding_recording_body),
                        main = stringResource(R.string.feature_onboarding_done),
                        onMain = { finish(false) },
                        quiet = stringResource(R.string.feature_onboarding_recording_now),
                        onQuiet = { finish(true) },
                    )
                }
            }
        }
    }
}

/**
 * One page: a picture, a title and a line or two, anything [content] adds, and at the bottom the
 * main action, full width, with the quiet one centred under it. TalkBack reads the title when the
 * page appears.
 */
@Composable
private fun SetupPage(
    icon: ImageVector?,
    title: String,
    body: String,
    main: String,
    onMain: () -> Unit,
    done: Boolean = false,
    quiet: String? = null,
    onQuiet: () -> Unit = {},
    /** Drawn instead of [icon]'s circle, such as the app's own icon. */
    art: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxSize().semantics { paneTitle = title }) {
        // Centred in the room above the buttons, scrolling only when it doesn't fit.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Spacer(Modifier.height(16.dp))
                if (art != null) {
                    art()
                    Spacer(Modifier.height(28.dp))
                } else if (icon != null) {
                    Illustration(icon, done)
                    Spacer(Modifier.height(28.dp))
                }
                FadingText(title, Modifier.semantics { heading() }) { text ->
                    Text(
                        text,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 26.sp, lineHeight = 32.sp),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                FadingText(body) { text ->
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                    )
                }
                Spacer(Modifier.height(24.dp))
                content()
                Spacer(Modifier.height(16.dp))
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FadingText(main) { text -> ParloButton(text, onMain, Modifier.fillMaxWidth()) }
            // The quiet action's room stays when there is none, so the main button never jumps.
            Box(Modifier.heightIn(min = 48.dp).padding(top = 4.dp), contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = quiet,
                    transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                    label = "quiet action",
                ) { text ->
                    if (text != null) {
                        ParloButton(text, onQuiet, style = ButtonStyle.Text)
                    } else {
                        Spacer(Modifier.height(48.dp))
                    }
                }
            }
        }
    }
}

/** [text] shown by [content], crossfading when it changes. */
@Composable
private fun FadingText(text: String, modifier: Modifier = Modifier, content: @Composable (String) -> Unit) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) using
                SizeTransform(clip = false)
        },
        modifier = modifier,
        label = "text",
    ) { content(it) }
}

/** The page's picture in a soft circle, which turns to a tick in the accent colour once the step is done. */
@Composable
private fun Illustration(icon: ImageVector, done: Boolean) {
    val background by animateColorAsState(
        if (done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.raisedOn(Backdrop.Page),
        ParloMotion.standard(),
        label = "illustration background",
    )
    val tint by animateColorAsState(
        if (done) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
        ParloMotion.standard(),
        label = "illustration tint",
    )
    Box(Modifier.size(104.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = if (done) ParloIcons.Check else icon,
            transitionSpec = {
                (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy(), initialScale = 0.6f)) togetherWith
                    (fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.6f))
            },
            label = "illustration",
        ) { shown ->
            Icon(shown, contentDescription = null, tint = tint, modifier = Modifier.size(48.dp))
        }
    }
}

/** Short pills, one per page: the current one long, the ones done in the accent colour. */
@Composable
private fun StepProgress(index: Int, count: Int, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.feature_onboarding_progress, index + 1, count)
    Row(
        modifier.clearAndSetSemantics {
            contentDescription = description
            progressBarRangeInfo = ProgressBarRangeInfo((index + 1).toFloat(), 1f..count.toFloat())
        },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { i ->
            val width by animateDpAsState(if (i == index) 24.dp else 8.dp, ParloMotion.bouncy(), label = "step width")
            val color by animateColorAsState(
                if (i <= index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ParloMotion.standard(),
                label = "step colour",
            )
            Box(Modifier.width(width).height(8.dp).clip(CircleShape).background(color))
        }
    }
}

/** What the permissions are for, one line each, with a tick that pops in once allowed. */
@Composable
private fun PermissionList(granted: Set<SetupPermission>) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = ParloSpacing.cardMargin + 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(vertical = 8.dp)) {
            SetupPermission.on(Build.VERSION.SDK_INT).forEach { permission ->
                PermissionRow(permission, permission in granted)
            }
        }
    }
}

@Composable
private fun PermissionRow(permission: SetupPermission, allowed: Boolean) {
    val title = stringResource(permission.title())
    val why = stringResource(permission.why())
    val status = stringResource(
        pick(
            allowed,
            R.string.feature_onboarding_permission_allowed,
            R.string.feature_onboarding_permission_not_allowed,
        ),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = "$title. $why. $status" }
            .padding(horizontal = ParloSpacing.rowInset, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            permission.icon(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(why, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            // Named in full: inside a Box, not the Row or Column scope's own variant.
            androidx.compose.animation.AnimatedVisibility(
                visible = allowed,
                enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy(), initialScale = 0.4f),
                exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.4f),
            ) {
                Icon(
                    ParloIcons.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

private fun pick(condition: Boolean, whenTrue: Int, whenFalse: Int) = if (condition) whenTrue else whenFalse

private fun SetupPermission.title() = when (this) {
    SetupPermission.Contacts -> R.string.feature_onboarding_permission_contacts
    SetupPermission.CallLog -> R.string.feature_onboarding_permission_call_log
    SetupPermission.Phone -> R.string.feature_onboarding_permission_phone
    SetupPermission.Notifications -> R.string.feature_onboarding_permission_notifications
}

private fun SetupPermission.why() = when (this) {
    SetupPermission.Contacts -> R.string.feature_onboarding_permission_contacts_why
    SetupPermission.CallLog -> R.string.feature_onboarding_permission_call_log_why
    SetupPermission.Phone -> R.string.feature_onboarding_permission_phone_why
    SetupPermission.Notifications -> R.string.feature_onboarding_permission_notifications_why
}

private fun SetupPermission.icon() = when (this) {
    SetupPermission.Contacts -> ParloIcons.AddressBook
    SetupPermission.CallLog -> ParloIcons.ClockCounterClockwise
    SetupPermission.Phone -> ParloIcons.Phone
    SetupPermission.Notifications -> ParloIcons.ChatCircleDots
}
