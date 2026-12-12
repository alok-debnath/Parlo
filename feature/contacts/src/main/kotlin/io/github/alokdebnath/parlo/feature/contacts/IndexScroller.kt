package io.github.alokdebnath.parlo.feature.contacts

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/**
 * One UI's A–Z strip along the edge of the contact list: tap or drag over a letter to jump to it.
 * Hidden from TalkBack, which has its own fast navigation.
 */
@Composable
internal fun IndexScroller(letters: List<String>, onLetter: (String) -> Unit, modifier: Modifier = Modifier) {
    if (letters.size < 2) return
    val haptics = LocalHapticFeedback.current
    var height by remember { mutableIntStateOf(1) }
    var last by remember { mutableIntStateOf(-1) }

    fun select(y: Float) {
        val index = ((y / height) * letters.size).toInt().coerceIn(0, letters.lastIndex)
        if (index != last) {
            last = index
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onLetter(letters[index])
        }
    }

    Column(
        modifier = modifier
            .width(28.dp)
            .padding(vertical = 8.dp)
            .clearAndSetSemantics {}
            .onSizeChanged { height = it.height.coerceAtLeast(1) }
            .pointerInput(letters) { detectTapGestures { select(it.y) } }
            .pointerInput(letters) {
                detectVerticalDragGestures(onDragEnd = { last = -1 }) { change, _ -> select(change.position.y) }
            },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEach { letter ->
            Text(
                letter,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
