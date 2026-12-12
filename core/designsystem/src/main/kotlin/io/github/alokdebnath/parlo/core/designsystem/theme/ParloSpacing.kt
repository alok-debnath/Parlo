package io.github.alokdebnath.parlo.core.designsystem.theme

import androidx.compose.ui.unit.dp

/**
 * The few horizontal measures every screen shares, so titles, captions, notes and row text all
 * start on the same line.
 */
object ParloSpacing {
    /** From the screen edge to a card's edge. */
    val cardMargin = 8.dp

    /** From a card's edge to the text inside it. */
    val rowInset = 20.dp

    /** From the screen edge to text: screen titles, captions above cards, notes under them. */
    val textStart = cardMargin + rowInset
}
