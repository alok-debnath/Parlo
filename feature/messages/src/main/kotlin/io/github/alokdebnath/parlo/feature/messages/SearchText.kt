package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

/** The part of [body] around the first match of [query], so a long message shows where it matched. */
internal fun excerpt(body: String, query: String, before: Int = EXCERPT_LEAD): String {
    val flat = body.replace('\n', ' ')
    val at = flat.indexOf(query.trim(), ignoreCase = true)
    if (at <= before) return flat
    return "…" + flat.substring(at - before).trimStart()
}

/** [text] with every match of [query] in bold and [color]. */
internal fun highlighted(text: String, query: String, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    val needle = query.trim()
    if (needle.isEmpty()) return@buildAnnotatedString
    var from = 0
    while (true) {
        val at = text.indexOf(needle, from, ignoreCase = true)
        if (at < 0) break
        addStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold), at, at + needle.length)
        from = at + needle.length
    }
}

private const val EXCERPT_LEAD = 24
