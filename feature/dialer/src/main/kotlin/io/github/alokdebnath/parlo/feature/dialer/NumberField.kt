package io.github.alokdebnath.parlo.feature.dialer

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.insert
import androidx.compose.ui.text.TextRange

/** Characters that can be dialled; everything else in a number is there to make it readable. */
internal fun Char.isDialable(): Boolean = isDigit() || this in "+*#,;"

/** Types [char] at the cursor, in place of whatever is selected. */
internal fun TextFieldState.typeAtCursor(char: Char) = edit {
    val at = selection.min
    replace(at, selection.max, char.toString())
    selection = TextRange(at + 1)
}

/** Swaps the character before the cursor, the one just typed, for [char]. */
internal fun TextFieldState.replaceBeforeCursor(char: Char) = edit {
    val at = selection.min
    if (at > 0) replace(at - 1, at, char.toString())
    selection = TextRange(at)
}

/** Deletes what is selected, or the character before the cursor. */
internal fun TextFieldState.deleteAtCursor() = edit {
    val from = if (selection.collapsed) (selection.min - 1).coerceAtLeast(0) else selection.min
    delete(from, selection.max)
    selection = TextRange(from)
}

/** Keeps only what can be dialled of text pasted or typed into the number ("Call (555) 123-4567"), with plain digits. */
internal val DialableOnly = InputTransformation {
    for (i in length - 1 downTo 0) {
        val char = charAt(i)
        if (!char.isDialable()) {
            delete(i, i + 1)
        } else if (char.isDigit() && char !in '0'..'9') {
            replace(i, i + 1, char.digitToInt().toString())
        }
    }
}

/** Shows the number as [country] writes it. The spaces are only drawn: the cursor steps over them and copies leave them out. */
internal class NumberFormat(private val country: String) : OutputTransformation {
    override fun androidx.compose.foundation.text.input.TextFieldBuffer.transformOutput() {
        val number = toString()
        separatorsIn(number, formatForDisplay(number, country)).asReversed().forEach { (at, text) -> insert(at, text) }
    }
}

/**
 * What [formatted] adds to [number]: each run of separators, with the position in [number] it goes
 * before. Empty when [formatted] is not [number] with separators added, so it is then shown as typed.
 */
internal fun separatorsIn(number: String, formatted: String): List<Pair<Int, String>> {
    val added = mutableListOf<Pair<Int, String>>()
    var at = 0
    for (char in formatted) {
        when {
            at < number.length && char == number[at] -> at++
            char.isDialable() -> return emptyList()
            added.lastOrNull()?.first == at -> added[added.lastIndex] = at to added.last().second + char
            else -> added += at to char.toString()
        }
    }
    return if (at == number.length) added.filter { it.first < number.length } else emptyList()
}

/** The characters of [new] that were not in [old]: where a digit was typed or a number pasted. Empty when it only shrank. */
internal fun insertedRange(old: String, new: String): IntRange {
    if (new.length <= old.length) return IntRange.EMPTY
    val before = old.commonPrefixWith(new).length
    val after = old.drop(before).commonSuffixWith(new.drop(before)).length
    return before until new.length - after
}
