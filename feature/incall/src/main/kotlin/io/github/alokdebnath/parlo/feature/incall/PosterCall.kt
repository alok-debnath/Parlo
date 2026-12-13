package io.github.alokdebnath.parlo.feature.incall

import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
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
import kotlinx.coroutines.delay

// The Poster call design: the caller's photo fills the screen, the name sits on it at the top and
// the controls are frosted glass over a blur that builds up towards the bottom. Only the
// presentation lives here; the buttons and sheets are the same ones the other designs use.

/** The poster's photo layer, which the glass buttons blur. Null outside the Poster design. */
internal val LocalPosterHaze = staticCompositionLocalOf<HazeState?> { null }

/**
 * False when the screen on show replaces another poster screen (answering, ending): its controls
 * are already where they belong, so they don't rise in again.
 */
internal val LocalRiseIn = compositionLocalOf { true }

/** The soft shadow under text over the photo, for the name and the button labels. */
@Composable
internal fun posterTextStyle(): TextStyle =
    LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 12f))

/** True while [CallPanel] draws its buttons as glass. */
internal val LocalGlassControls = compositionLocalOf { false }

// Blur needs RenderEffect, which starts at Android 12.
private val CanBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

// Haze draws a progressive blur with a RuntimeShader from Android 13; on 12 it falls back to
// stacked layers, which look banded.
private val CanProgressiveBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

private const val GLASS_BLUR_RADIUS = 28
private const val FOOT_BLUR_RADIUS = 36
private const val FOOT_HEIGHT_FRACTION = 0.55f
private const val ENTRANCE_STAGGER_MILLIS = 60L

/** The tint of a glass button: light over a blur, a little stronger where there is nothing to blur. */
internal fun posterGlassFill(): Color = Color.White.copy(alpha = if (CanBlur) 0.14f else 0.24f)

/**
 * Frosted glass for a button: the photo behind it blurred (Android 12+), and a thin rim of light
 * that is brighter at the top. Add a translucent fill with [posterGlassFill].
 */
@Composable
internal fun Modifier.posterGlass(shape: Shape = CircleShape): Modifier {
    val haze = LocalPosterHaze.current
    val rim = Modifier.border(
        0.75.dp,
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.08f))),
        shape,
    )
    if (haze == null || !CanBlur) return this.then(rim)
    val style = remember {
        HazeBlurStyle {
            blurRadius(GLASS_BLUR_RADIUS.dp)
            noiseFactor(0f)
        }
    }
    return this.hazeBlur(input = HazeInput.Sources(haze), style = style).then(rim)
}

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
    }
}

/**
 * The poster itself, behind every call screen: the photo (or a colour poster made from the name),
 * a scrim for the name at the top and, at the bottom, a blur that builds up from clear to strong.
 * [callId] is null before any call is known; [ending] darkens it as the call ends.
 */
@Composable
internal fun PosterBackdrop(callId: String?, caller: CallerInfo?, ending: Boolean, hazeState: HazeState) {
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0D12))) {
        // A new call's poster fades in over the last one; the same call keeps its poster through
        // answer and end, with the caller's name or photo updating in place.
        AnimatedContent(
            targetState = callId?.let { it to caller },
            contentKey = { it?.first },
            transitionSpec = { fadeIn(ParloMotion.gentle()) togetherWith fadeOut(ParloMotion.gentle()) },
            label = "poster",
        ) { target ->
            val shown = target?.second
            if (shown != null) {
                val entrance = remember { Animatable(0f) }
                LaunchedEffect(Unit) { entrance.animateTo(1f, ParloMotion.gentle()) }
                Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            val t = entrance.value
                            alpha = t.coerceIn(0f, 1f)
                            val scale = 1.08f - 0.08f * t
                            scaleX = scale
                            scaleY = scale
                        },
                    ) {
                        PosterFill(shown.name)
                        PosterPhoto(shown)
                    }
                }
            }
        }
        // Keeps the name legible on a bright photo.
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.4f)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.2f), Color.Transparent),
                    ),
                ),
        )
        PosterFoot(hazeState, Modifier.align(Alignment.BottomCenter))
        val dim = animateFloatAsState(if (ending) 0.4f else 0f, ParloMotion.gentle(), label = "poster dim")
        Box(Modifier.matchParentSize().graphicsLayer { alpha = dim.value }.background(Color.Black))
    }
}

/**
 * The foot of the poster: the photo blurred more and more towards the bottom (Android 12+), under
 * a gentle dark tint so white buttons keep their contrast on a bright photo. Before Android 12
 * the tint alone is a smooth multi-stop fade.
 */
@Composable
private fun PosterFoot(hazeState: HazeState, modifier: Modifier) {
    val blurStyle = remember {
        HazeBlurStyle {
            blurRadius(FOOT_BLUR_RADIUS.dp)
            noiseFactor(0f)
            if (CanProgressiveBlur) {
                progressive(HazeProgressive.verticalGradient(startIntensity = 0f, endIntensity = 1f))
            } else {
                // Android 12: Haze's progressive blur is only smooth with the shader of Android 13,
                // so a plain blur fades in under a mask instead.
                mask(Brush.verticalGradient(0f to Color.Transparent, 0.8f to Color.Black, 1f to Color.Black))
            }
        }
    }
    val tint = if (CanBlur) {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.5f to Color.Black.copy(alpha = 0.2f),
            1f to Color.Black.copy(alpha = 0.55f),
        )
    } else {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.25f to Color.Black.copy(alpha = 0.1f),
            0.5f to Color.Black.copy(alpha = 0.3f),
            0.75f to Color.Black.copy(alpha = 0.55f),
            1f to Color.Black.copy(alpha = 0.78f),
        )
    }
    Box(modifier.fillMaxWidth().fillMaxHeight(FOOT_HEIGHT_FRACTION)) {
        if (CanBlur) {
            Box(Modifier.matchParentSize().hazeBlur(input = HazeInput.Sources(hazeState), style = blurStyle))
        }
        Box(Modifier.matchParentSize().background(tint))
    }
}

/** A colour poster for a caller with no photo: just colour and light, from the colour the avatar picks. */
@Composable
private fun PosterFill(name: String?) {
    val (_, letter) = avatarColors(name)
    val hue = remember(letter) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(letter.toArgb(), it) }[0]
    }
    // The name can resolve after the poster shows; the colours glide to the new ones.
    val top = animateColorAsState(Color.hsv(hue, 0.5f, 0.62f), ParloMotion.gentle(), label = "poster top")
    val bottom = animateColorAsState(
        Color.hsv((hue + 24f) % 360f, 0.6f, 0.22f),
        ParloMotion.gentle(),
        label = "poster bottom",
    )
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
private fun PosterPhoto(caller: CallerInfo) {
    val thumbnail = caller.photoUri ?: return
    val full = remember(caller.contactId) { caller.contactId?.let(::fullPhotoUri) }
    var model by remember(thumbnail, full) { mutableStateOf(full ?: thumbnail) }
    var loaded by remember(model) { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (loaded) 1f else 0f, ParloMotion.gentle(), label = "poster photo")
    // Not cached: Coil keys by URI, and an edited contact photo keeps its URI.
    val context = LocalContext.current
    val request = remember(model) {
        ImageRequest.Builder(context)
            .data(model)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha },
        onSuccess = { loaded = true },
        onError = { if (model != thumbnail) model = thumbnail },
    )
}

private fun fullPhotoUri(contactId: Long): String {
    val contact = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
    return Uri.withAppendedPath(contact, ContactsContract.Contacts.Photo.DISPLAY_PHOTO).toString()
}

/**
 * The name large at the top of the poster with the number and the status (SIM, running timer,
 * recording) under it, on a soft shadow. The top leaves room for the ⋮ button.
 */
@Composable
internal fun PosterHeader(call: OngoingCall, state: InCallUiState, recordingSince: Long?) {
    CompositionLocalProvider(LocalTextStyle provides posterTextStyle()) {
        Column(Modifier.fillMaxWidth().padding(top = 52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CallTitle(call, state)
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
internal fun PosterIncomingCall(call: OngoingCall, state: InCallUiState, viewModel: InCallViewModel) {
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
                    circleModifier = Modifier.posterGlass(),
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
                    circleModifier = Modifier.posterGlass(),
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
    val fill by animateColorAsState(posterGlassFill(), ParloMotion.standard(), label = "secondary fill")
    RoundAction(
        icon = icon,
        label = label,
        onClick = onClick,
        size = 52.dp,
        containerColor = fill,
        contentColor = Color.White,
        circleModifier = Modifier.posterGlass(),
    )
}
