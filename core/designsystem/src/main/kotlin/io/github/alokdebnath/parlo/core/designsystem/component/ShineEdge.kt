package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * The colours of a raised surface's edge, set by the theme. The rim is [top] where light catches
 * the top edge and fades to [side] over [ShineEdgeFade], so the surface reads as lit from above;
 * in light mode both are one soft hairline, since the shadow already lifts the surface.
 */
@Immutable
data class EdgeColors(val top: Color, val side: Color) {
    companion object {
        val Light = EdgeColors(top = Color.Black.copy(alpha = 0.06f), side = Color.Black.copy(alpha = 0.06f))
        val Dark = EdgeColors(top = Color.White.copy(alpha = 0.16f), side = Color.White.copy(alpha = 0.06f))
    }

    /** The other theme's set, for a surface drawn in the inverse colours (a message bar). */
    fun inverse(): EdgeColors = if (this == Dark) Light else Dark
}

/** The theme's [EdgeColors]; [ParloTheme] provides the light or dark set. */
val LocalEdgeColors = staticCompositionLocalOf { EdgeColors.Dark }

/** How far down the bright top of the rim fades into the sides. */
private val ShineEdgeFade = 36.dp

/** The rim's width: thin, but wide enough to draw evenly round the corners. */
internal val ShineEdgeWidth = 0.75.dp

/**
 * The shine edge of a raised surface: an even rim just inside [shape], bright along the top and
 * fading down the sides, drawn over the content. Nothing sits outside the surface, so it never
 * doubles a neighbour's edge. Put it after the background.
 *
 * Rows of one card draw only the card's outer edge: [top] and [bottom] say whether this row's
 * top or bottom is the card's, so the joins between rows stay clean and only the card's first
 * row carries the lit top. The [colors] are read here, in composition, so a theme switch redraws
 * every edge.
 */
@Composable
fun Modifier.shineEdge(
    shape: Shape,
    top: Boolean = true,
    bottom: Boolean = true,
    colors: EdgeColors = LocalEdgeColors.current,
): Modifier = this then ShineEdgeElement(shape, top, bottom, colors)

private data class ShineEdgeElement(val shape: Shape, val top: Boolean, val bottom: Boolean, val colors: EdgeColors) :
    ModifierNodeElement<ShineEdgeNode>() {
    override fun create() = ShineEdgeNode(shape, top, bottom, colors)

    override fun update(node: ShineEdgeNode) {
        node.update(shape, top, bottom, colors)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "shineEdge"
        properties["shape"] = shape
        properties["top"] = top
        properties["bottom"] = bottom
    }
}

private class ShineEdgeNode(
    private var shape: Shape,
    private var top: Boolean,
    private var bottom: Boolean,
    private var colors: EdgeColors,
) : Modifier.Node(),
    DrawModifierNode {

    // The rim's path, kept until the size, direction, density or shape change.
    private var cachedSize = Size.Unspecified
    private var cachedDirection: LayoutDirection? = null
    private var cachedDensity = 0f
    private val rim = Path()

    // The rim's brush, kept until its colours, top or the density change.
    private var brush: Brush? = null

    fun update(shape: Shape, top: Boolean, bottom: Boolean, colors: EdgeColors) {
        if (colors != this.colors || top != this.top) brush = null
        this.colors = colors
        if (shape != this.shape || top != this.top || bottom != this.bottom) cachedSize = Size.Unspecified
        this.shape = shape
        this.top = top
        this.bottom = bottom
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (size.minDimension <= 0f) return
        val width = ShineEdgeWidth.toPx().coerceAtLeast(1f)
        if (size != cachedSize || layoutDirection != cachedDirection || density != cachedDensity) {
            // The outline half a stroke inside the surface: the stroke then lies wholly within it
            // at an even width, with no clipping to thin it at the corners. An edge shared with a
            // neighbouring row is pushed past the bounds, so the sides run on unbroken into the
            // next row and only the shared line itself is cut away.
            val rimTop = if (top) width / 2f else -width
            val rimBottom = if (bottom) size.height - width / 2f else size.height + width
            rim.rewind()
            rim.addOutline(shape.createOutline(Size(size.width - width, rimBottom - rimTop), layoutDirection, this))
            rim.translate(Offset(width / 2f, rimTop))
            cachedSize = size
            cachedDirection = layoutDirection
            cachedDensity = density
            brush = null
        }
        val rimBrush = brush ?: rimBrush(top, colors).also { brush = it }
        clipRect { drawPath(rim, rimBrush, style = Stroke(width = width)) }
    }
}

internal fun Density.rimBrush(top: Boolean, colors: EdgeColors): Brush = if (top && colors.top != colors.side) {
    Brush.verticalGradient(0f to colors.top, 1f to colors.side, endY = ShineEdgeFade.toPx())
} else {
    SolidColor(colors.side)
}
