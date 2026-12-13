package io.github.alokdebnath.parlo.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Test

class RollingNumberTest {
    @Test
    fun splitsAroundTheFirstNumber() {
        assertEquals(NumberParts("", "12", " selected"), splitAroundNumber("12 selected"))
        assertEquals(NumberParts("Selected: ", "3", ""), splitAroundNumber("Selected: 3"))
    }

    @Test
    fun textWithoutANumberStaysWhole() {
        assertEquals(NumberParts("Select items", "", ""), splitAroundNumber("Select items"))
    }
}
