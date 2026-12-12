package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        KEYS.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { key ->
                    DialpadKey(key, showLetters, onKey, onLongPress, onKeyUp, Modifier.weight(1f))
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
    modifier: Modifier,
) {
    Box(
        modifier = modifier
            .padding(horizontal = 12.dp)
            .heightIn(max = 76.dp)
            .aspectRatio(1.35f)
            .clip(CircleShape)
            .pressable(
                onClick = {
                    onKey(key.digit)
                    onKeyUp()
                },
                onLongClick = {
                    if (!onLongPress(key.digit)) onKey(key.digit)
                    onKeyUp()
                },
                pressedScale = 0.9f,
            )
            .semantics { contentDescription = key.digit.toString() },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = key.digit.toString(),
                fontFamily = Geist,
                fontWeight = FontWeight.Normal,
                fontSize = 32.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (showLetters) {
                Text(
                    text = key.letters,
                    fontFamily = Geist,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    letterSpacing = 1.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
