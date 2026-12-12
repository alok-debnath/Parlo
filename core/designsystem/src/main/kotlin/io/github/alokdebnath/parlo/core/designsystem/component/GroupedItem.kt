package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion

/**
 * Draws one row of a One UI card group inside a lazy list: the first row gets rounded top
 * corners, the last row rounded bottom corners, so consecutive rows read as one card.
 */
@Composable
fun Modifier.groupedItem(index: Int, count: Int): Modifier {
    val radius = CARD_RADIUS
    val shape = RoundedCornerShape(
        topStart = if (index == 0) radius else 0.dp,
        topEnd = if (index == 0) radius else 0.dp,
        bottomStart = if (index == count - 1) radius else 0.dp,
        bottomEnd = if (index == count - 1) radius else 0.dp,
    )
    return padding(horizontal = CARD_MARGIN)
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainer)
}

/**
 * Like the index form, for a card whose rows can split apart: a row that lifts into its own
 * card (One UI's expanded call) rounds all its corners and gets a gap above and below, and its
 * neighbours round off where they meet it. Corners and gaps animate.
 */
@Composable
fun Modifier.groupedItem(
    roundTop: Boolean,
    roundBottom: Boolean,
    gapTop: Boolean = false,
    gapBottom: Boolean = false,
): Modifier {
    val top by animateDpAsState(if (roundTop) CARD_RADIUS else 0.dp, ParloMotion.standard(), label = "top corners")
    val bottom by animateDpAsState(if (roundBottom) CARD_RADIUS else 0.dp, ParloMotion.standard(), label = "bottom")
    val above by animateDpAsState(if (gapTop) SPLIT_GAP else 0.dp, ParloMotion.standard(), label = "gap above")
    val below by animateDpAsState(if (gapBottom) SPLIT_GAP else 0.dp, ParloMotion.standard(), label = "gap below")
    return padding(top = above, bottom = below)
        .padding(horizontal = CARD_MARGIN)
        .clip(RoundedCornerShape(top, top, bottom, bottom))
        .background(MaterialTheme.colorScheme.surfaceContainer)
}

private val SPLIT_GAP = 12.dp

/**
 * Adds a One UI card of [rows] to a lazy list, with an optional caption above it, dividers
 * between rows and a gap below it, so consecutive cards never touch.
 */
fun LazyListScope.cardGroup(key: String, header: String? = null, rows: List<@Composable () -> Unit>) {
    if (rows.isEmpty()) return
    if (header != null) stickySection(key = "$key-header") { header }
    rows.forEachIndexed { index, row ->
        item(key = "$key-$index") {
            Column(Modifier.groupedItem(index, rows.size)) {
                row()
                if (index < rows.size - 1) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = ROW_PADDING),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
    item(key = "$key-gap") { Spacer(Modifier.height(CARD_GAP)) }
}

private val CARD_GAP = 16.dp

/**
 * A section caption that pins under the bar while its rows scroll beneath it, as One UI's do.
 * Under itself it paints the page colour into the two top corners of the card below, so a card
 * passing under the caption stays rounded instead of being cut straight.
 */
fun LazyListScope.stickySection(key: Any, text: @Composable () -> String) {
    stickyHeader(key = key, contentType = "section") {
        // Fades in and out when a section comes or goes; its position is the pinning's business.
        PinnedCaption(text(), Modifier.animateItem(placementSpec = null))
    }
}

@Composable
private fun PinnedCaption(text: String, modifier: Modifier) {
    val page = MaterialTheme.colorScheme.background
    SectionHeader(
        text,
        modifier
            .fillMaxWidth()
            .background(page)
            .drawWithCache {
                val margin = CARD_MARGIN.toPx()
                val radius = CARD_RADIUS.toPx()
                val top = size.height
                // Page-coloured fillets just below the caption, over the card's top corners.
                val fillets = Path().apply {
                    moveTo(margin, top)
                    lineTo(margin + radius, top)
                    arcTo(Rect(margin, top, margin + radius * 2, top + radius * 2), 270f, -90f, false)
                    close()
                    moveTo(size.width - margin, top)
                    lineTo(size.width - margin - radius, top)
                    arcTo(
                        Rect(size.width - margin - radius * 2, top, size.width - margin, top + radius * 2),
                        270f,
                        90f,
                        false,
                    )
                    close()
                }
                onDrawWithContent {
                    drawContent()
                    drawPath(fillets, page)
                }
            },
    )
}
