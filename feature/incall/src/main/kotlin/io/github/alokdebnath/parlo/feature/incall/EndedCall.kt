package io.github.alokdebnath.parlo.feature.incall

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.RoundAction
import io.github.alokdebnath.parlo.core.designsystem.format.formatElapsed
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.model.looksLikePhoneNumber
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import kotlinx.coroutines.delay

/**
 * The screen for the moment after a call: laid out like the live one so the avatar and name stay
 * where they were, with how long it lasted and one-tap Call back and Message.
 */
@Composable
internal fun EndedCall(
    call: OngoingCall,
    state: InCallUiState,
    viewModel: CallActions,
    poster: Boolean,
    /** Called on each action taken here, so the screen stays up a while longer. */
    onActed: () -> Unit,
) {
    val ended = call.copy(state = CallState.Disconnected)
    val context = LocalContext.current
    val caller = state.caller(call)
    // The call is gone from Telecom, so the length is fixed when this screen first appears.
    val duration = remember {
        call.connectedAtMillis?.let { formatElapsed(((System.currentTimeMillis() - it) / 1_000).coerceAtLeast(0)) }
    }
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    val canReach = call.number.isNotEmpty() && !call.isConference && !call.isEmergency
    // Laid out exactly like ActiveCall: same header row, title, avatar area and bottom panel, so
    // nothing moves when the call ends; only the status text changes.
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        if (poster) {
            PosterHeader(ended, state, recordingSince = null)
        } else {
            Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(48.dp), contentAlignment = Alignment.Center) {
                CallStatusLine(ended)
            }
            Spacer(Modifier.height(24.dp))
            CallTitle(ended, state)
        }
        // The avatar stays centred where the live screen had it; what was typed on the keypad
        // sits under it, at the foot of this area, so the avatar doesn't move to make room.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!call.isConference && !poster) Avatar(name = caller.name, photoUri = caller.photoUri, size = 112.dp)
                Box(Modifier.height(DURATION_SLOT), contentAlignment = Alignment.Center) {
                    if (duration != null) {
                        val chip by animateColorAsState(
                            if (poster) MaterialTheme.colorScheme.colorOf(Backdrop.Overlay) else Color.Transparent,
                            ParloMotion.standard(),
                            label = "duration chip",
                        )
                        Text(
                            stringResource(R.string.feature_incall_duration, duration),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            // Mid-screen over the photo, where no shade is laid: on a chip there.
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(chip)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            val typed = state.typed(call)
            if (typed.isNotEmpty()) {
                androidx.compose.animation.AnimatedVisibility(
                    visibleState = shown,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = fadeIn(ParloMotion.standard()) + expandVertically(ParloMotion.standard()),
                    exit = fadeOut(ParloMotion.standard()),
                ) {
                    TypedDuringCall(
                        digits = typed,
                        onCopied = onActed,
                        onCall = { viewModel.callTyped(call) },
                        onMessage = {
                            onActed()
                            ExternalActions.message(context, typed)
                        },
                        onAddContact = {
                            onActed()
                            ExternalActions.addToContact(context, typed)
                        },
                    )
                }
            }
        }
        // The live panel, invisible and untouchable, keeps the height the buttons had; the
        // actions fade in where it was.
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.graphicsLayer { alpha = 0f }.inert(true),
            ) {
                // Nothing to blur for a panel no one sees.
                CompositionLocalProvider(LocalCallHaze provides null) {
                    CallPanel(call = ended, state = state, viewModel = viewModel, poster = poster)
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visibleState = shown,
                enter = fadeIn(ParloMotion.standard()) + slideInVertically(ParloMotion.gentle()) { it / 4 },
                exit = fadeOut(ParloMotion.standard()),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    if (canReach) {
                        RoundAction(
                            icon = ParloIcons.PhoneFill,
                            label = stringResource(R.string.feature_incall_call_back),
                            onClick = { viewModel.callBack(call) },
                            size = 64.dp,
                            containerColor = callGlassFill(),
                            circleModifier = Modifier.callGlass(),
                        )
                        RoundAction(
                            icon = ParloIcons.ChatCircleDots,
                            label = stringResource(R.string.feature_incall_message),
                            onClick = { ExternalActions.message(context, call.number) },
                            size = 64.dp,
                            containerColor = callGlassFill(),
                            circleModifier = Modifier.callGlass(),
                        )
                    }
                }
            }
        }
    }
}

private const val COPIED_MILLIS = 2_000L

/**
 * What was typed on the keypad during the call (an extension, a code, a number read out), on a
 * glass card. Copy is always offered; Call, Message and Add to contacts only when it looks like a
 * phone number. Copying says so in place for a moment, on every Android version, and TalkBack
 * reads it. While the phone is locked the digits are masked and the actions hidden.
 */
@Composable
private fun TypedDuringCall(
    digits: String,
    onCopied: () -> Unit,
    onCall: () -> Unit,
    onMessage: () -> Unit,
    onAddContact: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val locked = rememberKeyguardLocked()
    val dialable = remember(digits) { looksLikePhoneNumber(digits) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(COPIED_MILLIS)
            copied = false
        }
    }
    val shape = RoundedCornerShape(28.dp)
    val copyLabel = stringResource(R.string.feature_incall_typed_label)
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .clip(shape)
            .callGlass(shape)
            .callGlassBackground()
            .animateContentSize(ParloMotion.standard())
            .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            AnimatedContent(
                targetState = when {
                    locked -> R.string.feature_incall_typed_locked
                    copied -> R.string.feature_incall_typed_copied
                    else -> R.string.feature_incall_typed_label
                },
                transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                label = "typed label",
            ) { label ->
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            AnimatedContent(
                targetState = locked,
                transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                label = "typed digits",
            ) { hidden ->
                Text(
                    if (hidden) MASK else digits,
                    style = ParloThemeExtras.typography.number.copy(fontSize = 22.sp, lineHeight = 28.sp),
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                    // The mask means nothing read aloud; the label above already says why.
                    modifier = if (hidden) Modifier.clearAndSetSemantics {} else Modifier,
                )
            }
        }
        AnimatedVisibility(
            visible = !locked,
            enter = fadeIn(ParloMotion.standard()) + expandHorizontally(ParloMotion.standard()),
            exit = fadeOut(ParloMotion.standard()) + shrinkHorizontally(ParloMotion.standard()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedContent(
                    targetState = copied,
                    transitionSpec = {
                        (
                            fadeIn(
                                ParloMotion.standard(),
                            ) + scaleIn(ParloMotion.bouncy(), initialScale = 0.7f)
                            ) togetherWith
                            fadeOut(ParloMotion.standard())
                    },
                    label = "copy icon",
                ) { done ->
                    ParloIconButton(
                        icon = if (done) ParloIcons.Check else ParloIcons.Copy,
                        contentDescription = stringResource(R.string.feature_incall_typed_copy),
                        onClick = {
                            // Sensitive: Android 13+ masks it in its clipboard preview.
                            ExternalActions.copy(context, copyLabel, digits, sensitive = true)
                            haptics.confirm()
                            copied = true
                            onCopied()
                        },
                    )
                }
                if (dialable) {
                    ParloIconButton(ParloIcons.Phone, stringResource(R.string.feature_incall_typed_call), onCall)
                    ParloIconButton(
                        ParloIcons.ChatCircleDots,
                        stringResource(R.string.feature_incall_typed_message),
                        onMessage,
                    )
                    ParloIconButton(
                        ParloIcons.UserPlus,
                        stringResource(R.string.feature_incall_typed_add_contact),
                        onAddContact,
                    )
                }
            }
        }
    }
}

private const val MASK = "\u2022\u2022\u2022\u2022"

/**
 * Whether the phone is locked, kept current: the call screen shows over the lock screen, and
 * unlocking (or the screen going off) changes what may be shown.
 */
@Composable
private fun rememberKeyguardLocked(): Boolean {
    val context = LocalContext.current
    val keyguard = remember(context) { context.getSystemService(KeyguardManager::class.java) }
    var locked by remember { mutableStateOf(keyguard?.isKeyguardLocked ?: false) }
    DisposableEffect(context, keyguard) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                locked = keyguard?.isKeyguardLocked ?: false
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        // Exported because System UI, an app of its own, sends the unlock. Only the system may send either.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    LifecycleResumeEffect(keyguard) {
        locked = keyguard?.isKeyguardLocked ?: false
        onPauseOrDispose {}
    }
    return locked
}
