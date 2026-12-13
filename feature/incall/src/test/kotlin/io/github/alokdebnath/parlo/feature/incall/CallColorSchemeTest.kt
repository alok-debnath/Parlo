package io.github.alokdebnath.parlo.feature.incall

import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ContrastRules
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloDark
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import io.github.alokdebnath.parlo.core.designsystem.theme.composite
import io.github.alokdebnath.parlo.core.designsystem.theme.contrastRatio
import io.github.alokdebnath.parlo.core.designsystem.theme.lightnessDifference
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The call screen's own colours keep Parlo's layering where they are opaque: its sheets, menus
 * and notices, and the buttons and fields on them. (Its glass sits over a photo or the aurora,
 * which no test can know.)
 */
class CallColorSchemeTest {
    private val scheme = callColorScheme(ParloDark)
    private val overlay = scheme.colorOf(Backdrop.Overlay)
    private val raised = scheme.raisedOn(Backdrop.Overlay)

    @Test
    fun overlaysAreOpaque() {
        assertTrue("the overlay colour must be opaque, is alpha ${overlay.alpha}", overlay.alpha == 1f)
        assertTrue("raised on overlay must be opaque, is alpha ${raised.alpha}", raised.alpha == 1f)
    }

    @Test
    fun buttonsStandApartFromSheets() {
        val delta = lightnessDifference(overlay, raised)
        assertTrue(
            "a button on a sheet differs from the sheet by ΔL* %.1f, needs %.1f"
                .format(delta, ContrastRules.LAYER_LIGHTNESS),
            delta >= ContrastRules.LAYER_LIGHTNESS,
        )
    }

    @Test
    fun textReadsOnSheetsAndTheirButtons() {
        val failures = buildList {
            for ((surfaceName, surface) in listOf("sheet" to overlay, "button on sheet" to raised)) {
                for ((name, color) in listOf(
                    "onSurface" to scheme.onSurface,
                    "onSurfaceVariant" to scheme.onSurfaceVariant,
                    "primary" to scheme.primary,
                    "error" to scheme.error,
                )) {
                    val ratio = contrastRatio(composite(color, surface), surface)
                    if (ratio < ContrastRules.TEXT) add("$name on $surfaceName is %.2f:1".format(ratio))
                }
            }
        }
        assertTrue("needs ${ContrastRules.TEXT}:1 —\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
