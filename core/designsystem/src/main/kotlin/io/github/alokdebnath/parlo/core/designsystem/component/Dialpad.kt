package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Geist

private data class DialKey(val digit: Char, val letters: String)

private val KEYS = listOf(
    listOf(DialKey('1', ""), DialKey('2', "ABC"), DialKey('3', "DEF")),
    listOf(DialKey('4', "GHI"), DialKey('5', "JKL"), DialKey('6', "MNO")),
    listOf(DialKey('7', "PQRS"), DialKey('8', "TUV"), DialKey('9', "WXYZ")),
    listOf(DialKey('*', ""), DialKey('0', "+"), DialKey('#', "")),
)

/**
 * The 12-key phone keypad. [onLongPress] gets the long-pressed digit (for 0 → +, 1 → voicemail,
 * 2–9 → speed dial) and returns true when it handled it.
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

@OptIn(ExperimentalFoundationApi::class)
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
    // One UI's keys: plain digits, with a soft circle that fades in only while pressed.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val highlight by animateColorAsState(
        if (pressed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f) else Color.Transparent,
        ParloMotion.standard(),
        label = "key highlight",
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .padding(vertical = 5.dp)
                .size(keySize)
                .clip(CircleShape)
                .background(highlight)
                .pressable(
                    onClick = {
                        onKey(key.digit)
                        onKeyUp()
                    },
                    onLongClick = {
                        if (!onLongPress(key.digit)) onKey(key.digit)
                        onKeyUp()
                    },
                    pressedScale = 0.94f,
                    onLongClickLabel = longPressLabel,
                    ripple = false,
                    interactionSource = interaction,
                )
                .semantics { contentDescription = spoken },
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

val KEY_SIZE = 72.dp
