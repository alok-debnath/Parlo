package io.github.alokdebnath.parlo.feature.incall

import android.content.ContentUris
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import io.github.alokdebnath.parlo.core.designsystem.component.RoundAction
import io.github.alokdebnath.parlo.core.designsystem.component.avatarColors
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloRed
import io.github.alokdebnath.parlo.core.model.CallCapability
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.OngoingCall
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The Poster call design: the caller's photo fills the screen, the name sits on it at the top and
// the controls are frosted glass (CallGlass.kt) over a blur that builds up towards the bottom. Only the
// presentation lives here; the buttons and sheets are the same ones the other designs use.

/**
 * False when the screen on show replaces another poster screen (answering, ending): its controls
 * are already where they belong, so they don't rise in again.
 */
internal val LocalRiseIn = compositionLocalOf { true }

/**
 * The soft shadow under text over the photo, for the name and the button labels: dark under light
 * [ink], a faint light one under dark ink. It only refines the edges; legibility comes from the
 * ink and the shade chosen in PhotoLegibility.
 */
@Composable
internal fun posterTextStyle(ink: Color = Color.White): TextStyle {
    val shadow = if (ink.luminance() > 0.5f) Color.Black.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.35f)
    return LocalTextStyle.current.copy(shadow = Shadow(shadow, blurRadius = 12f))
}

private const val ENTRANCE_STAGGER_MILLIS = 60L

/**
 * Rises into place from below, fading in, [index] steps after the first. Springs, so the controls
 * settle softly one after another.
 */
@Composable
internal fun Modifier.riseIn(index: Int): Modifier {
    val play = LocalRiseIn.current
    val progress = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (play) {
            delay(index * ENTRANCE_STAGGER_MILLIS)
            progress.animateTo(1f, ParloMotion.bouncy())
        }
    }
    return graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 48.dp.toPx()
        // Each piece fades on its own instead of the button rendering offscreen while it rises.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

/**
 * The poster itself, behind every call screen: the photo (or a colour poster made from the name),
 * a scrim for the name at the top and, at the bottom, a blur that builds up from clear to strong.
 * [callId] is null before any call is known; [ending] darkens it as the call ends.
 */
@Composable
internal fun PosterBackdrop(
    callId: String?,
    caller: CallerInfo?,
    ending: Boolean,
    hazeState: HazeState,
    /** Called with what the photo looks like once it has been read (null if it couldn't be). */
    onSampled: (PosterLight?) -> Unit,
) {
    val dim = animateFloatAsState(if (ending) ENDING_DIM else 0f, ParloMotion.gentle(), label = "poster dim")
    val ink = LocalPosterInk.current
    Box(Modifier.fillMaxSize().background(PosterBase)) {
        // A new call's poster fades in over the last one; the same call keeps its poster through
        // answer and end, with the caller's name or photo updating in place. The first poster
        // has nothing to cross-fade with: it makes its own entrance below.
        AnimatedContent(
            targetState = callId?.let { it to caller },
            contentKey = { it?.first },
            transitionSpec = {
                if (initialState == null) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(ParloMotion.gentle()) togetherWith fadeOut(ParloMotion.gentle())
                }
            },
            label = "poster",
        ) { target ->
            val shown = target?.second
            if (shown != null) {
                val entrance = remember { Animatable(0f) }
                LaunchedEffect(Unit) { entrance.animateTo(1f, ParloMotion.gentle()) }
                Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
                    // Settles from a little larger while it fades up from the base colour. The fade
                    // paints the base over the poster instead of lowering the layer's alpha, which
                    // would render the whole screen offscreen on every frame of it.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scale = 1.08f - 0.08f * entrance.value
                                scaleX = scale
                                scaleY = scale
                            }
                            .drawWithContent {
                                drawContent()
                                val veil = 1f - entrance.value.coerceIn(0f, 1f)
                                if (veil > 0f) drawRect(PosterBase, alpha = veil)
                            },
                    ) {
                        PosterFill(shown.name)
                        PosterPhoto(shown, onSampled)
                    }
                    // Darkens as the call ends; inside the source too, so glass darkens with it.
                    Box(
                        Modifier.matchParentSize().drawBehind {
                            val shade = dim.value.coerceIn(0f, 1f)
                            if (shade > 0f) drawRect(Color.Black, alpha = shade)
                        },
                    )
                    // Keeps the name legible: only as much shade as the photo behind it makes the text
                    // need (none when it is already readable), dark under light text and light under
                    // dark. Over the dim, as it was measured, and at full strength through the whole
                    // band the text was measured in. Part of what glass blurs, so a blur laid over it
                    // carries the same shade.
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight(SCRIM_HEIGHT).drawBehind {
                            val scrim = ink?.scrim?.value ?: return@drawBehind
                            if (scrim.alpha > 0f) {
                                drawRect(
                                    Brush.verticalGradient(
                                        0f to scrim,
                                        SCRIM_HOLD to scrim,
                                        1f to scrim.copy(alpha = 0f),
                                    ),
                                )
                            }
                        },
                    )
                }
            }
        }
        CallFoot(
            hazeState,
            FootStyle.Poster,
            Modifier.align(Alignment.BottomCenter),
            tint = { ink?.footShade?.value ?: FootStyle.Poster.tint },
        )
    }
}

/** How tall the header's shade is, and how far down it that it holds full strength (the measured band). */
private const val SCRIM_HEIGHT = 0.42f
private const val SCRIM_HOLD = PhotoLegibility.TOP_BAND / SCRIM_HEIGHT

/** What shows before a poster has faded in, and around it while it settles. */
private val PosterBase = Color(0xFF0B0D12)

/** The hue of the colour poster for [name]: the one its avatar picks. */
@Composable
internal fun posterHue(name: String?): Float {
    val (_, letter) = avatarColors(name)
    return remember(letter) { FloatArray(3).also { android.graphics.Color.colorToHSV(letter.toArgb(), it) }[0] }
}

internal fun posterTop(hue: Float): Color = Color.hsv(hue, 0.5f, 0.62f)

internal fun posterBottom(hue: Float): Color = Color.hsv((hue + 24f) % 360f, 0.6f, 0.22f)

/** A colour poster for a caller with no photo: just colour and light, from the colour the avatar picks. */
@Composable
private fun PosterFill(name: String?) {
    val hue = posterHue(name)
    // The name can resolve after the poster shows; the colours glide to the new ones.
    val top = animateColorAsState(posterTop(hue), ParloMotion.gentle(), label = "poster top")
    val bottom = animateColorAsState(posterBottom(hue), ParloMotion.gentle(), label = "poster bottom")
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(top.value, bottom.value)))
                // A soft light off to one side, so the poster isn't a flat ramp.
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(size.width * 0.3f, size.height * 0.26f),
                        radius = size.maxDimension * 0.7f,
                    ),
                )
            },
    )
}

/**
 * The caller's photo, cropped to fill, fading in over the colour poster once loaded. A contact's
 * full-size photo is tried first (the usual thumbnail is too small for a whole screen), then
 * the thumbnail the rest of the app uses.
 */
@Composable
private fun PosterPhoto(caller: CallerInfo, onSampled: (PosterLight?) -> Unit) {
    val thumbnail = caller.photoUri ?: return
    val full = remember(caller.contactId) { caller.contactId?.let(::fullPhotoUri) }
    var model by remember(thumbnail, full) { mutableStateOf(full ?: thumbnail) }
    var loaded by remember(model) { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (loaded) 1f else 0f, ParloMotion.gentle(), label = "poster photo")
    // An edited contact photo keeps its URI, so the URI alone can't key a cached copy. The
    // full-size photo is kept in memory under its version as well, which changes with the photo;
    // anything without a version (the thumbnail) is read afresh every time.
    val context = LocalContext.current
    val version = caller.photoVersion.takeIf { model == full }
    val request = remember(model, version) {
        ImageRequest.Builder(context)
            .data(model)
            .apply {
                if (version != null) {
                    memoryCacheKey("poster:$model#$version")
                } else {
                    memoryCachePolicy(CachePolicy.DISABLED)
                }
            }
            .diskCachePolicy(CachePolicy.DISABLED)
            // Software, so the picture on show can be read for what text over it needs.
            .allowHardware(false)
            .build()
    }
    val configuration = LocalConfiguration.current
    val aspect = configuration.screenWidthDp.toFloat() / configuration.screenHeightDp.coerceAtLeast(1)
    val scope = rememberCoroutineScope()
    // Only the newest photo's sampling counts: an older, slower one must not overwrite it.
    var sampling by remember { mutableStateOf<Job?>(null) }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha },
        onSuccess = { success ->
            sampling?.cancel()
            sampling = scope.launch {
                // The photo fades in once its text has been planned, so it never shows under the
                // wrong ink.
                onSampled(sampleBitmap(success.result.image.toBitmap(), aspect))
                loaded = true
            }
        },
        onError = {
            sampling?.cancel()
            onSampled(null)
            if (model != thumbnail) model = thumbnail
        },
    )
}

private fun fullPhotoUri(contactId: Long): String {
    val contact = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
    return Uri.withAppendedPath(contact, ContactsContract.Contacts.Photo.DISPLAY_PHOTO).toString()
}

/**
 * The name large at the top of the poster with the number and the status (SIM, running timer,
 * recording) under it, on a soft shadow. The top leaves room for the ⋮ button. While the keypad
 * opens ([keypad] towards 1) the name shrinks and the [digits] typed appear under it.
 */
@Composable
internal fun PosterHeader(
    call: OngoingCall,
    state: InCallUiState,
    recordingSince: Long?,
    keypad: () -> Float = { 0f },
    digits: String? = null,
    keypadShown: Boolean = false,
    /** How far the name shrinks: with the keypad by default, or with whatever else covers the stage. */
    compact: () -> Float = keypad,
) {
    // With the keypad or the note up the photo is blurred and dimmed behind the name: white again.
    val covered by remember(compact) { derivedStateOf { compact() > 0.05f } }
    PosterInk(covered) {
        Column(Modifier.fillMaxWidth().padding(top = 52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CallTitle(call, state, compact = compact)
            if (digits != null) DtmfDigits(digits, keypad, shown = keypadShown)
            Spacer(Modifier.height(10.dp))
            CallStatusLine(call, recordingSince, sideClearance = 24.dp)
        }
    }
}

/**
 * The ringing screen of the Poster design: the poster, the name, and glass Decline and green
 * Answer buttons that rise in. Tapping answers or declines; the buttons are plain, labelled
 * buttons, so TalkBack needs nothing extra.
 */
@Composable
internal fun PosterIncomingCall(call: OngoingCall, state: InCallUiState, viewModel: CallActions) {
    var showMessages by rememberSaveable { mutableStateOf(false) }
    // One decision per call; if Telecom doesn't act on it, the buttons come back after a moment.
    var decided by remember { mutableStateOf(false) }
    LaunchedEffect(decided) {
        if (decided) {
            delay(RETRY_AFTER_MILLIS)
            decided = false
        }
    }
    val haptics = rememberHaptics()
    fun decide(feedback: () -> Unit, action: () -> Unit) {
        if (!decided) {
            decided = true
            feedback()
            action()
        }
    }
    val canMessage = CallCapability.RespondViaText in call.capabilities

    CompositionLocalProvider(LocalTextStyle provides posterTextStyle()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            PosterHeader(call, state, recordingSince = null)
            Spacer(Modifier.weight(1f))
            if (canMessage || state.canAssist) {
                Row(
                    Modifier.fillMaxWidth().riseIn(0),
                    horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
                ) {
                    if (canMessage) {
                        PosterSecondary(
                            ParloIcons.ChatCircleDots,
                            stringResource(R.string.feature_incall_decline_with_message),
                        ) { showMessages = true }
                    }
                    if (state.canAssist) {
                        PosterSecondary(
                            ParloIcons.Voicemail,
                            stringResource(R.string.feature_incall_send_to_assistant),
                        ) { viewModel.sendToAssistant(call) }
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, bottom = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                RoundAction(
                    icon = ParloIcons.PhoneDisconnectFill,
                    label = stringResource(R.string.feature_incall_decline),
                    onClick = { decide(haptics::reject) { viewModel.decline(call) } },
                    modifier = Modifier.riseIn(1),
                    enabled = !decided,
                    size = 72.dp,
                    containerColor = ParloRed.copy(alpha = 0.78f),
                    contentColor = Color.White,
                    haptic = false,
                    circleModifier = Modifier.callGlass(),
                )
                RoundAction(
                    icon = ParloIcons.PhoneFill,
                    label = stringResource(R.string.feature_incall_answer),
                    onClick = { decide(haptics::confirm) { viewModel.answer(call) } },
                    modifier = Modifier.riseIn(2),
                    enabled = !decided,
                    size = 72.dp,
                    containerColor = ParloGreen,
                    contentColor = Color.White,
                    haptic = false,
                    circleModifier = Modifier.callGlass(),
                )
            }
        }
    }
    if (showMessages) {
        QuickDeclineSheet(
            messages = state.settings.quickDeclineMessages,
            onSend = { message ->
                showMessages = false
                viewModel.decline(call, message)
            },
            onDismiss = { showMessages = false },
        )
    }
}

/** A smaller glass button above Decline and Answer: reply with a message, or the assistant. */
@Composable
private fun PosterSecondary(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val fill by animateColorAsState(callGlassFill(), ParloMotion.standard(), label = "secondary fill")
    RoundAction(
        icon = icon,
        label = label,
        onClick = onClick,
        size = 52.dp,
        containerColor = fill,
        contentColor = Color.White,
        circleModifier = Modifier.callGlass(),
    )
}
