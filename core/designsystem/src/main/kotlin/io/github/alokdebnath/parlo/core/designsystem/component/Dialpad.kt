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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        KEYS.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { key ->
                    DialpadKey(
                        key,
                        showLetters,
                        onKey,
                        onLongPress,
                        onKeyUp,
                        keySize,
                        longPressLabel(key.digit),
                        Modifier.weight(1f),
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
                .padding(vertical = 5.dp)
                .size(keySize)
                .graphicsLayer {
                    val scale = 1f - KEY_PRESS_DEPTH * highlight.value
                    scaleX = scale
                    scaleY = scale
                }
                .drawBehind { drawCircle(tint, alpha = HIGHLIGHT_ALPHA * highlight.value) }
                // The digit is typed the moment the finger lands, not when it lifts; holding on
                // then offers the key's long-press action, which replaces what was just typed.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        scope.launch { highlight.animateTo(1f, ParloMotion.press()) }
                        haptics.tap()
                        currentOnKey(key.digit)
                        // Null when the finger lifted or the gesture was taken over before the timeout.
                        val held = awaitLongPressOrCancellation(down.id)
                        if (held != null) {
                            if (currentOnLongPress(key.digit)) haptics.longPress()
                            waitForUpOrCancellation()
                        }
                        scope.launch { highlight.animateTo(0f, ParloMotion.press()) }
                        currentOnKeyUp()
                    }
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = spoken
                    role = Role.Button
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

private const val KEY_PRESS_DEPTH = 0.06f
private const val HIGHLIGHT_ALPHA = 0.08f

val KEY_SIZE = 72.dp
