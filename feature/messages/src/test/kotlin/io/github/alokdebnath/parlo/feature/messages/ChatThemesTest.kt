package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ContrastRules
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloDark
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloLight
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import io.github.alokdebnath.parlo.core.designsystem.theme.contrastRatio
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatThemesTest {
    private fun surfaces(scheme: ColorScheme): Map<String, Color> = buildMap {
        for (backdrop in Backdrop.entries) {
            put("$backdrop", scheme.colorOf(backdrop))
            put("$backdrop raised", scheme.raisedOn(backdrop))
        }
    }

    private fun audit(check: (name: String, palette: String, colors: BubbleColors, scheme: ColorScheme) -> String?) {
        val failures = ChatThemes.all.indices.flatMap { index ->
            listOf("light" to ParloLight, "dark" to ParloDark).mapNotNull { (palette, scheme) ->
                val colors = ChatThemes.all[index].colors(dark = palette == "dark")
                check("theme ${index + 1}", palette, colors, scheme)
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `text reads on every theme's bubble`() = audit { name, palette, colors, _ ->
        val ratio = contrastRatio(colors.onBubble, colors.bubble)
        "$name $palette: text on bubble is $ratio:1".takeIf { ratio < ContrastRules.TEXT }
    }

    @Test
    fun `a bubble reads on every surface it may sit on`() = audit { name, palette, colors, scheme ->
        // The send arrow and the composer take the bubble colour as their accent, and a link in
        // the composer is that colour as text on a page, card or raised button.
        surfaces(scheme).firstNotNullOfOrNull { (surface, color) ->
            val ratio = contrastRatio(colors.bubble, color)
            "$name $palette: bubble on $surface is $ratio:1".takeIf { ratio < ContrastRules.TEXT }
        }
    }

    @Test
    fun `a theme is looked up by its stored position`() {
        assertNull(ChatThemes.byIndex(null))
        assertNull(ChatThemes.byIndex(0))
        assertNull(ChatThemes.byIndex(ChatThemes.all.size + 1))
        assertEquals(ChatThemes.all.first(), ChatThemes.byIndex(1))
        assertEquals(ChatThemes.all.last(), ChatThemes.byIndex(ChatThemes.all.size))
    }
}
