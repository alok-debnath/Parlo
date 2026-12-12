package io.github.alokdebnath.parlo.feature.contacts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import kotlin.math.roundToInt

private val StripWidth = 28.dp
private val BubbleSize = 56.dp
private val StripPadding = 8.dp

/**
 * One UI's A-Z strip along the edge of the contact list: tap or drag over a letter to jump to it.
 * The letter under the finger floats beside it in a bubble. Hidden from TalkBack, which has its
 * own fast navigation.
 */
@Composable
internal fun IndexScroller(letters: List<String>, onLetter: (String) -> Unit, modifier: Modifier = Modifier) {
    if (letters.size < 2) return
    val haptics = rememberHaptics()
    val currentLetters by rememberUpdatedState(letters)
    val currentOnLetter by rememberUpdatedState(onLetter)
    var height by remember { mutableIntStateOf(1) }
    var active by remember { mutableIntStateOf(-1) }
    // The bubble keeps its last letter while it shrinks away.
    var lastLetter by remember { mutableIntStateOf(0) }
    // The bubble keeps its last place while it fades out. Its first appearance snaps to the
    // finger, and only moves after that glide between letters.
    val bubbleY = remember { Animatable(0f) }
    var gliding by remember { mutableStateOf(false) }
    LaunchedEffect(lastLetter, height, letters.size) {
        val target = (lastLetter + 0.5f) / letters.size * height
        if (gliding) bubbleY.animateTo(target, ParloMotion.press()) else bubbleY.snapTo(target)
        gliding = active >= 0
    }
    LaunchedEffect(active >= 0) { if (active < 0) gliding = false }

    fun select(y: Float) {
        val list = currentLetters
        val index = ((y / height) * list.size).toInt().coerceIn(0, list.lastIndex)
        if (index != active) {
            active = index
            lastLetter = index
            haptics.tick()
            currentOnLetter(list[index])
        }
    }

    // Wider than the strip so the bubble has room to draw to its left; only the strip takes touches.
    Box(modifier.width(StripWidth + BubbleSize + 16.dp)) {
        AnimatedVisibility(
            visible = active >= 0,
            modifier = Modifier.align(Alignment.TopStart).offset {
                IntOffset(0, (bubbleY.value + StripPadding.toPx() - BubbleSize.toPx() / 2).roundToInt())
            },
            enter = scaleIn(ParloMotion.bouncy(), initialScale = 0.4f) + fadeIn(ParloMotion.standard()),
            exit = scaleOut(ParloMotion.standard(), targetScale = 0.4f) + fadeOut(ParloMotion.standard()),
        ) {
            Box(
                Modifier.size(BubbleSize).background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    letters.getOrElse(lastLetter) { "" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(StripWidth)
                .padding(vertical = StripPadding)
                .clearAndSetSemantics {}
                .onSizeChanged { height = it.height.coerceAtLeast(1) }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        select(down.position.y)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            change.consume()
                            select(change.position.y)
                        }
                        active = -1
                    }
                },
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            letters.forEachIndexed { index, letter -> IndexLetter(letter, active = index == active) }
        }
    }
}

@Composable
private fun IndexLetter(letter: String, active: Boolean) {
    val color by animateColorAsState(
        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        ParloMotion.standard(),
        label = "letter colour",
    )
    Text(letter, style = MaterialTheme.typography.labelSmall, color = color)
}
