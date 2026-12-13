package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion

/**
 * Text with a number in it ("5 selected"), where only the number moves when it changes: it rolls
 * up as it grows and down as it shrinks, while the words around it stay put. The row eases to a
 * new width when the number gains or loses a digit.
 */
@Composable
fun RollingNumberText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val parts = remember(text) { splitAroundNumber(text) }
    Row(
        modifier
            .animateContentSize(ParloMotion.standard())
            // Read as one piece, not as three.
            .semantics(mergeDescendants = true) { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (parts.before.isNotEmpty()) Text(parts.before, style = style, modifier = Modifier.clearAndSetSemantics {})
        AnimatedContent(
            targetState = parts.number,
            transitionSpec = {
                val up = (targetState.toLongOrNull() ?: 0L) >= (initialState.toLongOrNull() ?: 0L)
                (slideInVertically(ParloMotion.standard()) { if (up) it else -it } + fadeIn(ParloMotion.standard()))
                    .togetherWith(
                        slideOutVertically(ParloMotion.standard()) { if (up) -it else it } +
                            fadeOut(ParloMotion.standard()),
                    )
                    .using(SizeTransform(clip = true))
            },
            label = "rolling number",
        ) { number ->
            Text(number, style = style, modifier = Modifier.clearAndSetSemantics {})
        }
        if (parts.after.isNotEmpty()) Text(parts.after, style = style, modifier = Modifier.clearAndSetSemantics {})
    }
}

/** [text] split into what comes before its first number, the number, and the rest. */
internal data class NumberParts(val before: String, val number: String, val after: String)

internal fun splitAroundNumber(text: String): NumberParts {
    val start = text.indexOfFirst(Char::isDigit)
    if (start < 0) return NumberParts(text, "", "")
    var end = start
    while (end < text.length && text[end].isDigit()) end++
    return NumberParts(text.substring(0, start), text.substring(start, end), text.substring(end))
}
