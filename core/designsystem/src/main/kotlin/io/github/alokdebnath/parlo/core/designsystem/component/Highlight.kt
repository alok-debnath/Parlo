package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

/** [text] with the character [ranges] (inclusive ends, any order, overlaps and overruns tolerated) in bold [color]. */
fun highlightRanges(text: String, ranges: List<IntRange>, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    val style = SpanStyle(color = color, fontWeight = FontWeight.SemiBold)
    var at = 0
    for (range in ranges.sortedBy { it.first }) {
        val start = maxOf(range.first, at)
        val end = minOf(range.last + 1, text.length)
        if (start >= end) continue
        addStyle(style, start, end)
        at = end
    }
}
