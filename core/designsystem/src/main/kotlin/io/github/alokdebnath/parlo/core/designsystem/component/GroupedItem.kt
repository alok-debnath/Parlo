package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion

/**
 * Draws one row of a One UI card group inside a lazy list: the first row gets rounded top
 * corners, the last row rounded bottom corners, so consecutive rows read as one card.
 */
@Composable
fun Modifier.groupedItem(index: Int, count: Int): Modifier = padding(horizontal = CARD_MARGIN)
    .cardShape(
        top = if (index == 0) CARD_RADIUS else 0.dp,
        bottom = if (index == count - 1) CARD_RADIUS else 0.dp,
    )
    .background(MaterialTheme.colorScheme.surfaceContainer)
    .cardEdge(top = index == 0, bottom = index == count - 1)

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
    // Critically damped: layout values must not overshoot (a negative gap would crash).
    val top by animateDpAsState(if (roundTop) CARD_RADIUS else 0.dp, ParloMotion.gentle(), label = "top corners")
    val bottom by animateDpAsState(if (roundBottom) CARD_RADIUS else 0.dp, ParloMotion.gentle(), label = "bottom")
    val above by animateDpAsState(if (gapTop) SPLIT_GAP else 0.dp, ParloMotion.gentle(), label = "gap above")
    val below by animateDpAsState(if (gapBottom) SPLIT_GAP else 0.dp, ParloMotion.gentle(), label = "gap below")
    // Springs overshoot a little past zero; padding and corners must never go negative.
    return padding(top = above.coerceAtLeast(0.dp), bottom = below.coerceAtLeast(0.dp))
        .padding(horizontal = CARD_MARGIN)
        .cardShape(top.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer)
        // While corners animate, a row still rounding off keeps its edge on that side.
        .cardEdge(
            top = roundTop || top > 0.dp,
            bottom = roundBottom || bottom > 0.dp,
            topRadius = top,
            bottomRadius = bottom,
        )
}

/**
 * The card's shine edge, drawn per row: only the card's own outer edges, so rows join cleanly.
 * Its corners follow the row's (animated) corners.
 */
@Composable
private fun Modifier.cardEdge(
    top: Boolean,
    bottom: Boolean,
    topRadius: Dp = if (top) CARD_RADIUS else 0.dp,
    bottomRadius: Dp = if (bottom) CARD_RADIUS else 0.dp,
): Modifier = shineEdge(
    RoundedCornerShape(
        topStart = topRadius.coerceAtLeast(0.dp),
        topEnd = topRadius.coerceAtLeast(0.dp),
        bottomEnd = bottomRadius.coerceAtLeast(0.dp),
        bottomStart = bottomRadius.coerceAtLeast(0.dp),
    ),
    top = top,
    bottom = bottom,
)

private val SPLIT_GAP = 12.dp

/**
 * Clips a card row to its rounded corners. When the card's last row is all that's left above
 * the list's top edge, its bottom corners shrink with it (to half of what is still in view),
 * matching the list's rounded edge, so the sliver stays a clean pill instead of pinching.
 */
@Composable
private fun Modifier.cardShape(top: Dp, bottom: Dp): Modifier {
    // Where this row's bottom sits in the list's viewport; updated on placement, read only
    // while drawing, so scrolling never recomposes.
    val visibleBottom = remember { mutableFloatStateOf(Float.MAX_VALUE) }
    // Only near the top edge does the value change the shape; elsewhere, skip the write so a
    // scroll doesn't re-run every row's layer each frame.
    val limit = with(LocalDensity.current) { bottom.toPx() * 2f }
    return onPlaced { coordinates ->
        if (limit <= 0f) return@onPlaced
        val value = coordinates.positionInParent().y + coordinates.size.height
        if (value < limit || visibleBottom.floatValue < limit) {
            visibleBottom.floatValue = if (value < limit) value else Float.MAX_VALUE
        }
    }.graphicsLayer {
        val topPx = top.toPx()
        val bottomPx = if (bottom > 0.dp) minOf(bottom.toPx(), visibleBottom.floatValue.coerceAtLeast(0f) / 2f) else 0f
        shape = RoundedCornerShape(topPx, topPx, bottomPx, bottomPx)
        clip = true
    }
}

/**
 * Adds a One UI card of [rows] to a lazy list, with an optional caption above it, dividers
 * between rows and a gap below it, so consecutive cards never touch.
 */
fun LazyListScope.cardGroup(key: String, header: String? = null, rows: List<@Composable () -> Unit>) {
    if (rows.isEmpty()) return
    if (header != null) stickySection(key = "$key-header") { header }
    rows.forEachIndexed { index, row ->
        item(key = "$key-$index", contentType = if (index == rows.size - 1) CARD_END else null) {
            // Animated: a card that gains or loses rows (or appears) eases everything below it,
            // and its corners follow its new first and last rows.
            Column(
                Modifier
                    .animateItem()
                    .groupedItem(roundTop = index == 0, roundBottom = index == rows.size - 1),
            ) {
                row()
                if (index < rows.size - 1) RowDivider()
            }
        }
    }
    item(key = "$key-gap") { Spacer(Modifier.animateItem().height(CARD_GAP)) }
}

/**
 * A card group for rows that come and go. Each row is paired with a key that stays the same for the same thing as
 * the list changes, so a removed row animates away, its neighbours' corners morph and a divider fades out
 * when its row becomes the last.
 */
@JvmName("keyedCardGroup")
fun LazyListScope.cardGroup(key: String, header: String? = null, keyedRows: List<Pair<Any, @Composable () -> Unit>>) {
    if (keyedRows.isEmpty()) return
    if (header != null) stickySection(key = "$key-header") { header }
    keyedRows.forEachIndexed { index, (rowKey, row) ->
        val last = index == keyedRows.lastIndex
        item(key = rowKey, contentType = if (last) CARD_END else null) {
            Column(Modifier.animateItem().groupedItem(roundTop = index == 0, roundBottom = last)) {
                row()
                AnimatedVisibility(
                    visible = !last,
                    enter = fadeIn(ParloMotion.standard()),
                    exit = fadeOut(ParloMotion.standard()),
                ) { RowDivider() }
            }
        }
    }
    item(key = "$key-gap") { Spacer(Modifier.animateItem().height(CARD_GAP)) }
}

/**
 * A one-item card in the same shape, margins and gap as a [cardGroup], for content that is not
 * a list of rows (a notice, a slider group, a text box). It eases in, out and aside like rows do.
 */
fun LazyListScope.singleCard(key: String, content: @Composable ColumnScope.() -> Unit) {
    item(key = key, contentType = CARD_END) {
        Column(
            Modifier
                .animateItem()
                .padding(bottom = CARD_GAP)
                .groupedItem(roundTop = true, roundBottom = true),
            content = content,
        )
    }
}

private val CARD_GAP = 16.dp

/**
 * The content type of the last row of a card. The list uses it to round its top edge no more than
 * the part of that card still in view allows, so a card almost scrolled away stays a clean,
 * smaller rounded shape instead of pinching. Give it to the last row of every card.
 */
const val CARD_END = "card-end"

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
