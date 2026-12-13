package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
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
    .cardSurface(
        top = if (index == 0) CARD_RADIUS else 0.dp,
        bottom = if (index == count - 1) CARD_RADIUS else 0.dp,
        edgeTop = index == 0,
        edgeBottom = index == count - 1,
    )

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
        .cardSurface(
            top = top.coerceAtLeast(0.dp),
            bottom = bottom.coerceAtLeast(0.dp),
            // While corners animate, a row still rounding off keeps its edge on that side.
            edgeTop = roundTop || top > 0.dp,
            edgeBottom = roundBottom || bottom > 0.dp,
        )
}

/**
 * Where a list's pinned caption ends and how much is left of the card sliding under it, shared
 * by the list's captions and card rows so both round the cut alike. Every card list on every
 * screen goes through this, so cards behave the same under the top bar and under a caption.
 */
@Stable
class CardEdges internal constructor(private val inert: Boolean = false) {
    constructor() : this(inert = false)

    // Read and written while placing, never while composing, so they need no snapshot state.
    internal var captionBottom = 0f
    internal var captionOwner: Any? = null
    internal var sliverOwner: Any? = null

    /** The visible height of the card ending just under the caption; the caption's cut fits it. */
    internal var sliver by mutableFloatStateOf(Float.MAX_VALUE)
        private set

    internal fun claimSliver(owner: Any, value: Float) {
        if (inert) return
        sliverOwner = owner
        if (sliver != value) sliver = value
    }

    internal fun releaseSliver(owner: Any) {
        if (sliverOwner !== owner) return
        sliverOwner = null
        sliver = Float.MAX_VALUE
    }
}

/**
 * The [CardEdges] of the list being drawn; [LargeHeaderList] provides one per list. Elsewhere
 * the default ignores claims, so unrelated lists never share an edge.
 */
val LocalCardEdges = staticCompositionLocalOf { CardEdges(inert = true) }

/**
 * A card row's surface: its shape, fill and shine edge, all from one shape. When the card's last
 * row is all that's left above the pinned caption (or the list's top edge), its bottom corners
 * shrink to half of what is still in view, so the sliver stays a clean pill instead of pinching,
 * and the caption's rounded cut shrinks with it.
 */
@Composable
private fun Modifier.cardSurface(top: Dp, bottom: Dp, edgeTop: Boolean, edgeBottom: Boolean): Modifier {
    val edges = LocalCardEdges.current
    val density = LocalDensity.current
    val owner = remember { Any() }
    // How much of this row is in view below the edge; tracked only near the edge, so scrolling
    // elsewhere never writes state.
    var shown by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    val limit = with(density) { bottom.toPx() * 2f }
    DisposableEffect(edges, owner) { onDispose { edges.releaseSliver(owner) } }
    val half = with(density) { (shown.coerceAtLeast(0f) / 2f).toDp() }
    val fitted = if (shown == Float.MAX_VALUE) bottom else minOf(bottom, half)
    val shape = remember(top, fitted) {
        RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = fitted, bottomStart = fitted)
    }
    return onPlaced { coordinates ->
        val rowTop = coordinates.positionInParent().y
        val visible = rowTop + coordinates.size.height - edges.captionBottom
        if (limit > 0f) {
            val next = if (visible < limit) visible else Float.MAX_VALUE
            if (next != shown) shown = next
        }
        // The card's last row under the caption tells the caption how much card is left.
        if (edgeBottom && rowTop < edges.captionBottom && visible > 0f) {
            // Capped where it stops mattering, so a tall card doesn't redraw the caption each frame.
            edges.claimSliver(owner, minOf(visible, limit))
        } else {
            edges.releaseSliver(owner)
        }
    }
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainer)
        .shineEdge(shape, top = edgeTop, bottom = edgeBottom)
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
        item(key = "$key-$index", contentType = if (index == rows.size - 1) CARD_END else null) {
            // Animated: a card that gains or loses rows (or appears) eases everything below it,
            // and its corners follow its new first and last rows.
            Column(
                Modifier
                    .animateItem()
                    // Cards span the list's width whatever their content, so they never shrink to fit it.
                    .fillMaxWidth()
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
            Column(Modifier.animateItem().fillMaxWidth().groupedItem(roundTop = index == 0, roundBottom = last)) {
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
                .fillMaxWidth()
                .groupedItem(roundTop = true, roundBottom = true),
            content = content,
        )
    }
    // The gap is its own item, as in a card group, so the card item ends where the card does and
    // the list's top edge rounds against the card, not the gap below it.
    item(key = "$key-gap") { Spacer(Modifier.animateItem().height(CARD_GAP)) }
}

/** The space between consecutive cards in a list. */
internal val CARD_GAP = 16.dp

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
    val edges = LocalCardEdges.current
    val owner = remember { Any() }
    DisposableEffect(edges, owner) {
        onDispose {
            if (edges.captionOwner === owner) {
                edges.captionOwner = null
                edges.captionBottom = 0f
            }
        }
    }
    val fillets = remember { Path() }
    SectionHeader(
        text,
        modifier
            .fillMaxWidth()
            .onPlaced { coordinates ->
                // Only the caption pinned at the top (or being pushed off it) sets the edge.
                val y = coordinates.positionInParent().y
                if (y <= PINNED_SLOP) {
                    edges.captionOwner = owner
                    edges.captionBottom = (y + coordinates.size.height).coerceAtLeast(0f)
                } else if (edges.captionOwner === owner) {
                    edges.captionOwner = null
                    edges.captionBottom = 0f
                }
            }
            .background(page)
            .drawWithContent {
                drawContent()
                val margin = CARD_MARGIN.toPx()
                // The cut fits what is left of the card below, like the card's own corners.
                val radius = minOf(CARD_RADIUS.toPx(), edges.sliver / 2f)
                if (radius <= 0f) return@drawWithContent
                val top = size.height
                // Page-coloured fillets just below the caption, over the card's top corners.
                fillets.rewind()
                fillets.apply {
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
                drawPath(fillets, page)
            },
    )
}

private const val PINNED_SLOP = 1f

/**
 * A list item that is a card of its own, such as an [IllustratedChoice] picker, with the same gap
 * below it as every other card, so the next card never touches it.
 */
fun LazyListScope.cardItem(key: String, content: @Composable () -> Unit) {
    item(key = key, contentType = CARD_END) {
        Box(Modifier.animateItem().fillMaxWidth()) { content() }
    }
    item(key = "$key-gap") { Spacer(Modifier.animateItem().height(CARD_GAP)) }
}
