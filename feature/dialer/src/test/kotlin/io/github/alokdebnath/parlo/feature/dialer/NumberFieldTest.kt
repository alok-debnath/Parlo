package io.github.alokdebnath.parlo.feature.dialer

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberFieldTest {
    private fun field(text: String, start: Int, end: Int = start) = TextFieldState(text, TextRange(start, end))

    private fun TextFieldState.check(text: String, cursor: Int) {
        assertEquals(text, this.text.toString())
        assertEquals(TextRange(cursor), selection)
    }

    @Test
    fun `keys type at the cursor and move it along`() {
        val field = field("5554567", 3)
        field.typeAtCursor('1')
        field.typeAtCursor('2')
        field.check("555124567", 5)
    }

    @Test
    fun `a key replaces what is selected, whichever way it was selected`() {
        field("5551234", 3, 7).apply { typeAtCursor('9') }.check("5559", 4)
        field("5551234", 7, 3).apply { typeAtCursor('9') }.check("5559", 4)
    }

    @Test
    fun `backspace deletes before the cursor, or the selection`() {
        field("5551234", 4).apply { deleteAtCursor() }.check("555234", 3)
        field("5551234", 0, 3).apply { deleteAtCursor() }.check("1234", 0)
    }

    @Test
    fun `backspace at the start or on nothing does nothing`() {
        field("5551234", 0).apply { deleteAtCursor() }.check("5551234", 0)
        field("", 0).apply { deleteAtCursor() }.check("", 0)
    }

    @Test
    fun `holding 0 swaps the zero just typed for a plus`() {
        field("05551234", 1).apply { replaceBeforeCursor('+') }.check("+5551234", 1)
        field("", 0).apply { replaceBeforeCursor('+') }.check("", 0)
    }

    @Test
    fun `separators are found where the formatter put them`() {
        assertEquals(listOf(5 to " "), separatorsIn("9876543210", "98765 43210"))
        assertEquals(listOf(0 to "(", 3 to ") ", 6 to "-"), separatorsIn("5551234567", "(555) 123-4567"))
        assertEquals(emptyList<Pair<Int, String>>(), separatorsIn("*#06#", "*#06#"))
    }

    @Test
    fun `a formatter that changes the number is not followed`() {
        assertEquals(emptyList<Pair<Int, String>>(), separatorsIn("5551234", "555 1235"))
        assertEquals(emptyList<Pair<Int, String>>(), separatorsIn("5551234", "555 123"))
        assertEquals(emptyList<Pair<Int, String>>(), separatorsIn("5551234", "+1 555 1234"))
    }

    @Test
    fun `new digits are found wherever they were typed`() {
        assertEquals(3..3, insertedRange("555", "5551"))
        assertEquals(1..2, insertedRange("987", "91287"))
        assertEquals(0..2, insertedRange("", "123"))
        assertTrue(insertedRange("5551", "555").isEmpty())
        assertTrue(insertedRange("555", "555").isEmpty())
    }

    @Test
    fun `pasted text keeps only what can be dialled, in plain digits`() {
        fun pasted(text: String) = TextFieldState(text).apply {
            edit { with(DialableOnly) { transformInput() } }
        }.text.toString()
        assertEquals("+16502530000", pasted("Call +1 (650) 253-0000"))
        assertEquals("*#06#", pasted("*#06#"))
        assertEquals("0123", pasted("\u0660\u0661\u0662\u0663"))
    }
}
