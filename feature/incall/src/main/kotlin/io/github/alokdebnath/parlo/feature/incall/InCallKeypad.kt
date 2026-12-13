package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import io.github.alokdebnath.parlo.core.designsystem.component.Dialpad
import io.github.alokdebnath.parlo.core.designsystem.component.DialpadKeyPadding
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import kotlin.math.roundToInt

// The in-call keypad, as on the iPhone: no sheet. The control grid gives way to twelve glass keys
// in the same place, the caller's name shrinks up to make room for the tones typed, and the end
// button stays put with Hide beside it. Every call design shares it.
//
// One spring, the keypad's progress (0 hidden, 1 shown), drives the whole morph. It is read only
// while laying out and drawing, so the morph never recomposes.

/** How small the caller's name gets while the keypad is open. */
internal const val COMPACT_TITLE_SCALE = 0.6f

/** How much of the morph is spent waiting for later items to start: higher is a longer cascade. */
private const val KEY_STAGGER = 0.4f
private const val CONTROL_STAGGER = 0.3f
private const val CONTROL_COUNT = 6
private const val KEY_COUNT = 12

/** How far below its place a key starts as it rises in. */
private val KeyRise = 28.dp

private val MaxKeySize = 78.dp
private val MinKeySize = 52.dp
private val KeyGap = 28.dp
private val RowSpacing = 8.dp

private val KeypadBottomGap = 8.dp

/**
 * One item's share of a staggered [progress]: item [order] of [count] starts a little after the
 * one before, all of them together spending [spread] of the run waiting their turn, and each
 * finishing in step with [progress] reaching 1. Running [progress] backwards reverses the order.
 */
internal fun staggered(progress: Float, order: Int, count: Int, spread: Float): Float {
    if (count <= 1 || spread <= 0f) return progress.coerceIn(0f, 1f)
    val delay = spread * order / (count - 1)
    return ((progress - delay) / (1f - spread)).coerceIn(0f, 1f)
}

/**
 * The twelve keys, frosted glass like the controls they replace. They grow in from the bottom row
 * up as [progress] rises, and fold away top row first as it falls. Touching a key types it at
 * once (with a haptic and a glow) and [onKeyUp] fires when the finger lifts. Holding 0 types +.
 */
@Composable
internal fun InCallKeypad(
    progress: () -> Float,
    onKey: (Char) -> Unit,
    onKeyUp: () -> Unit,
    onPlus: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    // A key held down as the keys are disabled or leave the screen still stops its tone: the key
    // reports its lift whatever ends the touch, and these catch the rest. Stopping is a no-op
    // when no tone is playing.
    val keyUp by rememberUpdatedState(onKeyUp)
    LaunchedEffect(enabled) { if (!enabled) keyUp() }
    DisposableEffect(Unit) { onDispose { keyUp() } }
    val plusLabel = stringResource(R.string.feature_incall_long_press_plus)
    // The keys sit on the veil, which already blurs the backdrop hard: blurring it again under
    // each of twelve keys would look the same and cost twelve more blur passes every frame.
    val glass = Modifier.callGlass(blur = false).background(callGlassFill())
    val keySize = rememberKeySize()
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Dialpad(
            onKey = onKey,
            onKeyUp = onKeyUp,
            onLongPress = { digit ->
                if (digit == '0') {
                    onPlus()
                    true
                } else {
                    false
                }
            },
            longPressLabel = { digit -> plusLabel.takeIf { digit == '0' } },
            keySize = keySize,
            rowSpacing = RowSpacing,
            keyBackground = glass,
            pressedAlpha = 0.32f,
            // Folding away, the keys let touches through to the controls coming back under them.
            enabled = enabled,
            keyModifier = { index ->
                // Bottom row first, left to right, so the keys rise out of where the controls were.
                val order = (3 - index / 3) * 3 + index % 3
                Modifier
                    .then(if (enabled) Modifier else Modifier.clearAndSetSemantics {})
                    .graphicsLayer {
                        val t = staggered(progress(), order, KEY_COUNT, KEY_STAGGER)
                        alpha = t
                        val scale = 0.6f + 0.4f * t
                        scaleX = scale
                        scaleY = scale
                        translationY = (1f - t) * KeyRise.toPx()
                    }
            },
            modifier = Modifier
                .padding(bottom = KeypadBottomGap)
                .widthIn(max = keySize * 3 + KeyGap * 3),
        )
    }
}

/**
 * The key size: as large as the iPhone's keys, smaller on a short screen, never below a
 * comfortable target. Worked out from the window, not from the room the keypad is given: that
 * room grows and shrinks every frame while the header animates, and the keys must not resize
 * (or recompose) along with it.
 */
@Composable
private fun rememberKeySize(): Dp {
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize.height
    val bars = WindowInsets.systemBars.let { it.getTop(density) + it.getBottom(density) }
    return remember(window, bars, density) {
        with(density) {
            val room = (window - bars).toDp() - KeypadChrome
            ((room - KeypadBottomGap - RowSpacing * 3) / 4 - DialpadKeyPadding * 2).coerceIn(MinKeySize, MaxKeySize)
        }
    }
}

/**
 * What the call screen keeps above and below the keys while they show: the header with the name
 * shrunk and the tones typed, and the end button's row.
 */
private val KeypadChrome = 294.dp

/**
 * Hides one of the six controls as the keypad comes in ([progress] towards 1): they shrink and
 * fade one after another, the reverse when the keypad goes.
 */
internal fun Modifier.morphOut(progress: () -> Float, order: Int): Modifier = graphicsLayer {
    val t = staggered(1f - progress(), CONTROL_COUNT - 1 - order, CONTROL_COUNT, CONTROL_STAGGER)
    alpha = t
    val scale = 0.7f + 0.3f * t
    scaleX = scale
    scaleY = scale
}

/**
 * Shrinks the content towards its top centre by [scale], taking correspondingly less room, so
 * what is under it moves up as it shrinks.
 */
internal fun Modifier.shrinkTowardsTop(scale: () -> Float): Modifier = this
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val height = (placeable.height * scale().coerceAtLeast(0f)).roundToInt()
        layout(placeable.width, height) { placeable.place(0, 0) }
    }
    .graphicsLayer {
        val s = scale()
        scaleX = s
        scaleY = s
        transformOrigin = TransformOrigin(0.5f, 0f)
    }

/** Opens the content's height with [progress], fading and sliding it in from just above. */
private fun Modifier.revealHeight(progress: () -> Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val t = progress().coerceIn(0f, 1f)
    layout(placeable.width, (placeable.height * t).roundToInt()) {
        placeable.placeWithLayer(0, 0) {
            val shown = progress().coerceIn(0f, 1f)
            alpha = shown
            translationY = -(1f - shown) * placeable.height * 0.5f
        }
    }
}

/**
 * The tones typed on the keypad, large, where the caller's name was. A long string shrinks to
 * fit, then loses its start rather than its latest digits. While [shown], TalkBack reads each change.
 */
@Composable
internal fun DtmfDigits(digits: String, progress: () -> Float, shown: Boolean) {
    Text(
        digits,
        style = ParloThemeExtras.typography.numberLarge.copy(
            fontSize = 40.sp,
            lineHeight = 48.sp,
            fontWeight = FontWeight.Light,
        ),
        autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 40.sp),
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.StartEllipsis,
        modifier = Modifier
            .fillMaxWidth()
            .revealHeight(progress)
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .then(
                // Hidden with the keypad, it has nothing to say.
                if (shown) {
                    Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                    }
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            ),
    )
}

/** The quiet text button beside the end button that puts the keypad away. */
@Composable
internal fun HideKeypadButton(onClick: () -> Unit) {
    val description = stringResource(R.string.feature_incall_hide_keypad)
    Text(
        stringResource(R.string.feature_incall_hide),
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(CircleShape)
            .pressable(onClick = onClick, pressedScale = PressScale.Button)
            .defaultMinSize(minWidth = 72.dp, minHeight = 48.dp)
            .semantics { contentDescription = description }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

/**
 * Takes the content out of reach while [inert]: no touches and nothing for TalkBack, for the
 * controls hidden under the keypad and the keys while they fold away.
 */
internal fun Modifier.inert(inert: Boolean): Modifier = if (!inert) {
    this
} else {
    this
        .clearAndSetSemantics {}
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
}

/**
 * What covers the backdrop while the keypad is open (faded in with [progress]), so the keys and
 * the tones typed read clearly. On the [poster] the photo is blurred hard (Android 12+) and dimmed
 * well, as a photo can be bright anywhere. The Aurora is already soft and dark: blurring it would
 * look no different and cost a full-screen blur every frame while its glows drift, so it is only
 * dimmed, a little.
 */
@Composable
internal fun KeypadVeil(progress: () -> Float, poster: Boolean) {
    val frost = LocalCallFrost.current
    val haze = LocalCallHaze.current.takeIf { poster && CanBlur && frost > 0f }
    val style = remember(frost) {
        HazeBlurStyle {
            blurRadius(VeilBlurRadius)
            noiseFactor(0f)
            alpha(frost)
        }
    }
    // Without a blur to soften it, the photo needs a little more shade behind white keys.
    val dim = when {
        !poster -> 0.28f
        else -> lerp(0.62f, 0.5f, if (haze != null) frost else 0f)
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            alpha = progress().coerceIn(0f, 1f)
            // The blur and the shade fade each on their own: no full-screen offscreen pass per frame.
            compositingStrategy = CompositingStrategy.ModulateAlpha
        },
    ) {
        if (haze != null) {
            Box(
                Modifier.fillMaxSize().hazeBlur(
                    input = HazeInput.Sources(haze),
                    style = style,
                    // Half-resolution input: at this strength it looks the same for far less work.
                    performanceMode = HazePerformanceMode.Performance,
                ),
            )
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
    }
}

private val VeilBlurRadius = 48.dp
