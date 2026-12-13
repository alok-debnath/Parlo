package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.Geist
import kotlinx.coroutines.launch

private data class DialKey(val digit: Char, val letters: String)

private val KEYS = listOf(
    listOf(DialKey('1', ""), DialKey('2', "ABC"), DialKey('3', "DEF")),
    listOf(DialKey('4', "GHI"), DialKey('5', "JKL"), DialKey('6', "MNO")),
    listOf(DialKey('7', "PQRS"), DialKey('8', "TUV"), DialKey('9', "WXYZ")),
    listOf(DialKey('*', ""), DialKey('0', "+"), DialKey('#', "")),
)

/**
 * The 12-key phone keypad. [onKey] fires the moment a key is touched, not when it lifts. Holding a
 * key calls [onLongPress] with its digit (0 → +, 1 → voicemail, 2–9 → speed dial); it returns true
 * when it handled it, and is then responsible for undoing the digit [onKey] already delivered.
 * [onKeyUp] fires when the finger leaves the key.
 */
@Composable
fun Dialpad(
    onKey: (Char) -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (Char) -> Boolean = { false },
    onKeyUp: () -> Unit = {},
    showLetters: Boolean = true,
    /** Key size; shrink it to fit short screens. */
    keySize: Dp = KEY_SIZE,
    /** What a long press on a digit does, for TalkBack; null when it does nothing special. */
    longPressLabel: (Char) -> String? = { null },
    /** Extra room between the rows of keys. */
    rowSpacing: Dp = 4.dp,
    /** Drawn inside each key's circle, under the digit: a fill or frosted glass. */
    keyBackground: Modifier = Modifier,
    /** How strongly the circle lights up while pressed: faint on a plain key, a glow on glass. */
    pressedAlpha: Float = HIGHLIGHT_ALPHA,
    /** Per key, by its place in reading order (0 is 1, 11 is #): for staggered entrances. */
    keyModifier: (index: Int) -> Modifier = { Modifier },
    /** False while the keypad goes away: the keys ignore touches, which pass to what is under them. */
    enabled: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(rowSpacing)) {
        KEYS.forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEachIndexed { columnIndex, key ->
                    DialpadKey(
                        key = key,
                        showLetters = showLetters,
                        onKey = onKey,
                        onLongPress = onLongPress,
                        onKeyUp = onKeyUp,
                        keySize = keySize,
                        longPressLabel = longPressLabel(key.digit),
                        keyBackground = keyBackground,
                        enabled = enabled,
                        pressedAlpha = pressedAlpha,
                        modifier = Modifier.weight(1f).then(keyModifier(rowIndex * row.size + columnIndex)),
                    )
                }
            }
        }
    }
}

@Composable
private fun DialpadKey(
    key: DialKey,
    showLetters: Boolean,
    onKey: (Char) -> Unit,
    onLongPress: (Char) -> Boolean,
    onKeyUp: () -> Unit,
    keySize: Dp,
    longPressLabel: String?,
    modifier: Modifier,
    keyBackground: Modifier,
    pressedAlpha: Float,
    enabled: Boolean,
) {
    val spoken = when (key.digit) {
        '*' -> stringResource(R.string.core_designsystem_key_star)
        '#' -> stringResource(R.string.core_designsystem_key_pound)
        else -> listOf(key.digit.toString(), key.letters).filter { it.isNotEmpty() }.joinToString(", ")
    }
    val haptics = rememberHaptics()
    val currentOnKey by rememberUpdatedState(onKey)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentOnKeyUp by rememberUpdatedState(onKeyUp)
    // One UI's keys: plain digits, with a soft circle that fades in only while pressed. Both the
    // circle and the press-in are read while drawing, so a press never recomposes the key.
    val scope = rememberCoroutineScope()
    val highlight = remember { Animatable(0f) }
    val tint = MaterialTheme.colorScheme.onSurface
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .padding(vertical = DialpadKeyPadding)
                .size(keySize)
                .graphicsLayer {
                    val scale = 1f - KEY_PRESS_DEPTH * highlight.value
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .then(keyBackground)
                .drawBehind { drawCircle(tint, alpha = pressedAlpha * highlight.value) }
                .keyTouches(
                    enabled = enabled,
                    onDown = {
                        scope.launch { highlight.animateTo(1f, ParloMotion.press()) }
                        haptics.tap()
                        currentOnKey(key.digit)
                    },
                    onHeld = { if (currentOnLongPress(key.digit)) haptics.longPress() },
                    onUp = {
                        scope.launch { highlight.animateTo(0f, ParloMotion.press()) }
                        currentOnKeyUp()
                    },
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = spoken
                    role = Role.Button
                    if (!enabled) disabled()
                    onClick {
                        onKey(key.digit)
                        onKeyUp()
                        true
                    }
                    if (longPressLabel != null) {
                        onLongClick(longPressLabel) {
                            onKey(key.digit)
                            val handled = onLongPress(key.digit)
                            onKeyUp()
                            handled
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = key.digit.toString(),
                    fontFamily = Geist,
                    fontWeight = FontWeight.Light,
                    fontSize = 34.sp,
                    lineHeight = 38.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (showLetters) {
                    Text(
                        text = key.letters,
                        fontFamily = Geist,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * A key's touches: [onDown] the moment the finger lands (the digit is typed then, not on lift),
 * [onHeld] if it stays past the long-press timeout, and [onUp] when the gesture ends however it
 * ends: lifted, taken over, or cut short because the key was disabled or left the screen, so a
 * tone started on down is always stopped. A disabled key has no touch handler at all, so touches
 * reach whatever is under it.
 */
private fun Modifier.keyTouches(enabled: Boolean, onDown: () -> Unit, onHeld: () -> Unit, onUp: () -> Unit): Modifier =
    if (!enabled) {
        this
    } else {
        pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                onDown()
                try {
                    // Null when the finger lifted or the gesture was taken over before the timeout.
                    if (awaitLongPressOrCancellation(down.id) != null) {
                        onHeld()
                        waitForUpOrCancellation()
                    }
                } finally {
                    onUp()
                }
            }
        }
    }

private const val KEY_PRESS_DEPTH = 0.06f
private const val HIGHLIGHT_ALPHA = 0.08f

val KEY_SIZE = 72.dp

/** The room above and below each key's circle. */
val DialpadKeyPadding = 5.dp
