package io.github.alokdebnath.parlo.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/**
 * What an element sits on. Parlo layers its surfaces the One UI way:
 *
 * | Backdrop  | Its colour         | Raised element on it      | Light              | Dark                   |
 * |-----------|--------------------|---------------------------|--------------------|------------------------|
 * | [Page]    | `background`       | `surfaceBright`           | white on grey      | grey on near-black     |
 * | [Card]    | `surfaceContainer` | `surfaceContainerHigh`    | soft grey on white | grey on dark grey      |
 * | [Overlay] | `surfaceBright`    | `surfaceContainerHighest` | grey on white      | lighter grey on grey   |
 * | [Highlight] | `secondaryContainer` | `surfaceBright`       | white on cool grey | darker grey on slate   |
 *
 * Some roles share a value: in light mode cards and overlays are both white, and in dark mode an
 * overlay is the same grey as a button on a card. Overlays are told apart by their shadow and the
 * scrim, not by colour.
 *
 * This table is the one place the layering lives. A component that draws a raised fill asks
 * [raisedOn] for it instead of naming a container colour, so the same button reads on a grey page
 * and on a white card. `SurfaceContrastTest` checks every row of it, for both palettes, against
 * [ContrastRules]; a palette change that makes two layers blend fails the build.
 */
enum class Backdrop {
    /** The screen itself, under everything else. */
    Page,

    /** A grouped card of rows on the page. */
    Card,

    /** A dialog, sheet or menu floating over the page and its cards. */
    Overlay,

    /**
     * A card that should read apart from the ordinary cards around it (the voice messages without
     * a call in Recents): a cool tone that is clearly darker than the page in light mode and
     * clearly lighter than a card in dark mode.
     */
    Highlight,
}

/** The colour of [backdrop] itself. */
fun ColorScheme.colorOf(backdrop: Backdrop): Color = when (backdrop) {
    Backdrop.Page -> background
    Backdrop.Card -> surfaceContainer
    Backdrop.Overlay -> surfaceBright
    Backdrop.Highlight -> secondaryContainer
}

/** The fill for a button, pill or field that sits on [backdrop]: visibly apart from it in light and dark. */
fun ColorScheme.raisedOn(backdrop: Backdrop): Color = when (backdrop) {
    Backdrop.Page -> surfaceBright
    Backdrop.Card -> surfaceContainerHigh
    Backdrop.Overlay -> surfaceContainerHighest
    Backdrop.Highlight -> surfaceBright
}
