package io.github.alokdebnath.parlo.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class PlainParagraphsTest {
    @Test
    fun stripsHeadingsLinksAndTables() {
        val markdown = """
            # Notices

            Parlo uses [Geist](https://example.com) and `code`.

            | Font | Licence |
            |---|---|
            | [Geist](https://x) | OFL 1.1 ([text](a.txt)) |
        """.trimIndent()
        assertEquals(
            listOf("Notices", "Parlo uses Geist and code.", "Geist — OFL 1.1 (text)"),
            plainParagraphs(markdown),
        )
    }

    @Test
    fun joinsWrappedLinesOfPlainText() {
        assertEquals(listOf("one two", "three"), plainParagraphs("one\ntwo\n\nthree\n"))
    }
}
