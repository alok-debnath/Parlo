package io.github.alokdebnath.parlo.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.alokdebnath.parlo.core.designsystem.component.DIVIDER_ALPHA
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards Parlo's palettes against colours that blend into what they sit on. Every check runs on
 * both palettes and reports each failing pair by name, colours and value, all at once.
 *
 * Which surface sits on which comes from [Backdrop], [colorOf] and [raisedOn], the same table
 * the components draw with. The dynamic (wallpaper) accents can't be checked here: only the
 * device knows them, and they replace nothing but the primary colours.
 */
class SurfaceContrastTest {
    private val palettes = listOf("ParloLight" to ParloLight, "ParloDark" to ParloDark)

    @Test
    fun layeredSurfacesStandApart() = audit {
        each { scheme ->
            for (backdrop in Backdrop.entries) {
                layer(backdrop.fill(scheme), backdrop.raised(scheme))
            }
            val page = Backdrop.Page.fill(scheme)
            layer(page, Backdrop.Card.fill(scheme))
            layer(page, Backdrop.Overlay.fill(scheme))
            // The highlighted card sits in the list among ordinary cards, so it must stand apart from both.
            layer(page, Backdrop.Highlight.fill(scheme))
            layer(Backdrop.Card.fill(scheme), Backdrop.Highlight.fill(scheme))
            // Not card against overlay: One UI draws dialogs and menus the colour of cards in
            // light mode and lifts them with a shadow and a scrim instead.
        }
    }

    @Test
    fun textReadsOnEverySurface() = audit {
        each { scheme ->
            val text = listOf(
                "onSurface" to scheme.onSurface,
                "onSurfaceVariant" to scheme.onSurfaceVariant,
                "primary" to scheme.primary,
            )
            for (surface in scheme.allSurfaces()) {
                for ((name, color) in text) contrast(name, color, surface, ContrastRules.TEXT)
            }
            contrast("onBackground", scheme.onBackground, Backdrop.Page.fill(scheme), ContrastRules.TEXT)
            // Red text (missed calls, destructive choices) sits on pages, cards and dialogs, not on fills.
            for (backdrop in Backdrop.entries) {
                contrast("error", scheme.error, backdrop.fill(scheme), ContrastRules.TEXT)
            }
        }
    }

    @Test
    fun actionIconsReadWhereTheyAppear() = audit {
        each { scheme ->
            // Call, message and WhatsApp icons: on the page and cards, and on round buttons on either.
            val onPageAndCards = listOf(
                Backdrop.Page.fill(scheme),
                Backdrop.Card.fill(scheme),
                Backdrop.Page.raised(scheme),
                Backdrop.Card.raised(scheme),
            )
            for (surface in onPageAndCards) {
                contrast("ParloGreen", ParloGreen, surface, ContrastRules.GRAPHIC)
                contrast("ActionBlue", ActionBlue, surface, ContrastRules.GRAPHIC)
                contrast("ActionWhatsApp", ActionWhatsApp, surface, ContrastRules.GRAPHIC)
                contrast("ParloRed", ParloRed, surface, ContrastRules.GRAPHIC)
            }
            // Switch and radio rings sit on cards and dialogs.
            for (backdrop in listOf(Backdrop.Card, Backdrop.Overlay)) {
                contrast("outline", scheme.outline, backdrop.fill(scheme), ContrastRules.GRAPHIC)
            }
        }
    }

    /** The voice messages card: its leading circle, chevron, unheard dot, trash and player sit on the Highlight layers. */
    @Test
    fun highlightCarriesItsContent() = audit {
        each { scheme ->
            val circle = Backdrop.Highlight.raised(scheme)
            contrast("primary icon", scheme.primary, circle, ContrastRules.GRAPHIC)
            for (surface in listOf(Backdrop.Highlight.fill(scheme), circle)) {
                contrast("onSurfaceVariant chevron", scheme.onSurfaceVariant, surface, ContrastRules.GRAPHIC)
                contrast("primary dot", scheme.primary, surface, ContrastRules.GRAPHIC)
                contrast("error trash", scheme.error, surface, ContrastRules.GRAPHIC)
            }
            // The player's play button: onPrimary on primary, which is on the raised fill.
            layer(circle, Named("primary play button", scheme.primary))
        }
    }

    @Test
    fun filledColoursCarryTheirContent() = audit {
        each { scheme ->
            pair("onPrimary on primary", scheme.onPrimary, scheme.primary, ContrastRules.TEXT)
            pair("onPrimaryContainer on primaryContainer", scheme.onPrimaryContainer, scheme.primaryContainer)
            pair("onSecondaryContainer on secondaryContainer", scheme.onSecondaryContainer, scheme.secondaryContainer)
            pair("onTertiaryContainer on tertiaryContainer", scheme.onTertiaryContainer, scheme.tertiaryContainer)
            pair("onErrorContainer on errorContainer", scheme.onErrorContainer, scheme.errorContainer)
            pair("inverseOnSurface on inverseSurface", scheme.inverseOnSurface, scheme.inverseSurface)
            pair("inversePrimary on inverseSurface", scheme.inversePrimary, scheme.inverseSurface)
        }
        // Answer, call and end-call buttons: a white glyph on a solid colour.
        pair("white on ParloGreen", Color.White, ParloGreen, ContrastRules.GRAPHIC)
        pair("white on ParloRed", Color.White, ParloRed, ContrastRules.GRAPHIC)
    }

    /** A hairline is held to the same lightness step as a layer: anything fainter vanishes outdoors. */
    @Test
    fun dividersShowOnCardsAndDialogs() = audit {
        each { scheme ->
            for (backdrop in listOf(Backdrop.Card, Backdrop.Overlay)) {
                val surface = backdrop.fill(scheme)
                val divider = composite(scheme.outlineVariant.copy(alpha = DIVIDER_ALPHA), surface.color)
                layer(surface, Named("divider (outlineVariant at $DIVIDER_ALPHA)", divider))
            }
        }
    }

    @Test
    fun avatarLettersRead() = audit {
        for ((label, colors) in listOf("light" to AvatarColorsLight, "dark" to AvatarColorsDark)) {
            colors.forEachIndexed { index, (tint, letter) ->
                pair("$label avatar $index letter", letter, tint, ContrastRules.TEXT)
            }
        }
    }

    // --- Helpers ---

    private data class Named(val name: String, val color: Color) {
        override fun toString() = "$name ${color.hex()}"
    }

    private fun Backdrop.fill(scheme: ColorScheme) = Named("$name (${fillRole()})", scheme.colorOf(this))

    private fun Backdrop.raised(scheme: ColorScheme) = Named("raised on $name (${raisedRole()})", scheme.raisedOn(this))

    private fun ColorScheme.allSurfaces(): List<Named> = Backdrop.entries.flatMap {
        listOf(it.fill(this), it.raised(this))
    }

    private inner class Audit {
        val failures = mutableListOf<String>()
        var palette = ""

        fun each(block: (ColorScheme) -> Unit) {
            for ((name, scheme) in palettes) {
                palette = name
                block(scheme)
            }
            palette = ""
        }

        fun layer(bottom: Named, top: Named) {
            val delta = lightnessDifference(bottom.color, top.color)
            if (delta < ContrastRules.LAYER_LIGHTNESS) {
                failures += "$palette: $top on $bottom differ by ΔL* %.1f, needs %.1f (contrast %.2f)".format(
                    delta,
                    ContrastRules.LAYER_LIGHTNESS,
                    contrastRatio(bottom.color, top.color),
                )
            }
        }

        fun contrast(role: String, color: Color, surface: Named, minimum: Double) {
            val content = Named(role, color)
            val ratio = contrastRatio(color, surface.color)
            if (ratio < minimum) {
                failures += "$palette: $content on $surface is %.2f:1, needs %.1f:1".format(ratio, minimum)
            }
        }

        fun pair(label: String, content: Color, background: Color, minimum: Double = ContrastRules.TEXT) {
            val ratio = contrastRatio(content, background)
            if (ratio < minimum) {
                val where = if (palette.isEmpty()) "" else "$palette: "
                failures += "$where$label (${content.hex()} on ${background.hex()}) is %.2f:1, needs %.1f:1".format(
                    ratio,
                    minimum,
                )
            }
        }
    }

    private fun audit(block: Audit.() -> Unit) {
        val audit = Audit().apply(block)
        assertTrue(
            "${audit.failures.size} colour pair(s) too close:\n" + audit.failures.joinToString("\n") { "  - $it" },
            audit.failures.isEmpty(),
        )
    }

    private companion object {
        fun Color.hex() = "#%06X".format(toArgb() and 0xFFFFFF)

        /** The roles behind [colorOf] and [raisedOn], for messages a person can act on. */
        fun Backdrop.fillRole() = when (this) {
            Backdrop.Page -> "background"
            Backdrop.Card -> "surfaceContainer"
            Backdrop.Overlay -> "surfaceBright"
            Backdrop.Highlight -> "secondaryContainer"
        }

        fun Backdrop.raisedRole() = when (this) {
            Backdrop.Page -> "surfaceBright"
            Backdrop.Card -> "surfaceContainerHigh"
            Backdrop.Overlay -> "surfaceContainerHighest"
            Backdrop.Highlight -> "surfaceBright"
        }
    }
}
