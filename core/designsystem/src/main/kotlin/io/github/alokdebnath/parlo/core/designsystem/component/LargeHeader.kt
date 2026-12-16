package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter

/**
 * A screen with One UI's extended app bar. Top-level screens show the large title first and
 * their actions row under it; sub-pages show the bar with the back button at the very top and
 * the large title under it. Then the content. Scrolling slides the bar up to the top and moves the
 * title into it, shrinking on the way, as one piece of text the eye can follow. When scrolling
 * stops halfway, the header settles fully open or fully closed.
 *
 * Every screen uses this, so titles, bars and content line up the same way everywhere.
 */
@Composable
fun LargeHeaderList(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    state: LazyListState = rememberLazyListState(),
    /** Only the bottom is used: room below the list, on top of the navigation bar's. */
    contentPadding: PaddingValues = PaddingValues(bottom = 96.dp),
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    /**
     * For a details page that leads with its own centred picture and name ([HeroHeader] as its
     * first item): no large title; the bar's small title fades in once the hero scrolls away.
     */
    hero: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    // The real width the title gets, known on the first frame, for telling whether it needs two lines.
    BoxWithConstraints(modifier.fillMaxSize()) {
        LargeHeaderContent(
            title,
            subtitle,
            state,
            contentPadding,
            navigationIcon,
            actions,
            constraints.maxWidth,
            hero,
            content,
        )
    }
}

@Composable
private fun LargeHeaderContent(
    title: String,
    subtitle: String?,
    state: LazyListState,
    contentPadding: PaddingValues,
    navigationIcon: (@Composable () -> Unit)?,
    actions: @Composable RowScope.() -> Unit,
    layoutWidth: Int,
    hero: Boolean,
    content: LazyListScope.() -> Unit,
) {
    val density = LocalDensity.current
    val titleStyle = ParloThemeExtras.typography.headerTitle
    // Sizes follow the title's own line height, so large font settings still fit.
    val lineHeight = with(density) { titleStyle.lineHeight.toDp() }
    val subtitleHeight = with(density) { MaterialTheme.typography.bodyMedium.lineHeight.toDp() }
    // A long title takes two lines while large; it can't morph into the one-line bar title then,
    // so it scrolls away with the page and the bar's own title fades in instead.
    val measurer = rememberTextMeasurer()
    val textWidth = (layoutWidth - with(density) { (TITLE_START + TITLE_END).roundToPx() }).coerceAtLeast(1)
    val layoutDirection = LocalLayoutDirection.current
    val scaleSmall = SMALL_TITLE_SIZE / titleStyle.fontSize.value
    // Room the title has once it shrinks into the bar, between the back arrow and the actions.
    val barRoom = layoutWidth - with(density) {
        ((if (navigationIcon != null) BAR_TITLE_START_WITH_BACK else TITLE_START) + BAR_ACTIONS_ROOM).roundToPx()
    }
    val titleLines = remember(title, titleStyle, textWidth, barRoom, density, layoutDirection) {
        val layout = measurer.measure(
            title,
            titleStyle,
            maxLines = 2,
            constraints = Constraints(maxWidth = textWidth),
            layoutDirection = layoutDirection,
            density = density,
        )
        // A one-line title too long to fit the bar once shrunk is treated as long too, so it
        // fades into the bar's own, ellipsised title instead of running under the actions.
        if (layout.lineCount == 1 && layout.size.width * scaleSmall > barRoom) 2 else layout.lineCount
    }
    // A hero page has no large title: the bar's own title fades in, as for long titles.
    val twoLines = hero || titleLines > 1
    // Sub-pages (with a back button) keep the bar at the very top and the title under it;
    // top-level screens put the title first and their actions row under it, as One UI does.
    val barOnTop = navigationIcon != null
    val titleTop = if (barOnTop) TITLE_TOP_UNDER_BAR else TITLE_TOP
    // Animated, so a subtitle or a second title line appearing eases the page down instead
    // of jumping it.
    val titleArea by animateDpAsState(
        if (hero) {
            HERO_COLLAPSE
        } else {
            titleTop + lineHeight * titleLines + TITLE_BOTTOM + if (subtitle != null) subtitleHeight else 0.dp
        },
        ParloMotion.gentle(),
        label = "title area",
    )
    val titleAreaPx = with(density) { titleArea.toPx() }
    val collapse by remember(state, titleAreaPx) {
        derivedStateOf {
            if (state.firstVisibleItemIndex > 0) {
                1f
            } else {
                (state.firstVisibleItemScrollOffset / titleAreaPx).coerceIn(0f, 1f)
            }
        }
    }

    // Never leave the title stranded halfway: settle open or closed when the finger lifts.
    LaunchedEffect(state, titleAreaPx) {
        snapshotFlow { state.isScrollInProgress }
            .filter { !it }
            // collectLatest: a new scroll cancels a settle in progress without ending this loop.
            .collectLatest {
                if (state.firstVisibleItemIndex == 0) {
                    val offset = state.firstVisibleItemScrollOffset.toFloat()
                    if (offset > 1f && offset < titleAreaPx - 1f) {
                        // Settle to the nearest end. A page too short to collapse fully always
                        // opens back up, so its title never rests half shrunk.
                        val forward = state.canScrollForward && offset > titleAreaPx / 2
                        state.animateScrollBy(
                            if (forward) titleAreaPx - offset else -offset,
                            ParloMotion.standard(),
                        )
                    }
                }
            }
    }

    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val rtl = layoutDirection == LayoutDirection.Rtl
    val startLarge = TITLE_START
    val startSmall = if (navigationIcon != null) BAR_TITLE_START_WITH_BACK else ParloSpacing.textStart

    // Opaque, so screens never show through each other while they slide.
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),

    ) {
        // The list starts under the bar, so pinned section captions stop right below it, and its
        // top edge is rounded at the cards' margins: a card sliding under the bar keeps its round
        // corners, as on One UI, instead of being cut straight. Anything wider than the cards
        // is trimmed the same way in that top band.
        // LazyColumn places sticky items after regular rows. Read the measured pin position
        // so both the rows and the overlay use this frame's edge during a handoff.
        val captionBottom by remember(state) {
            derivedStateOf {
                val pin = state.layoutInfo.visibleItemsInfo.firstOrNull {
                    it.contentType == CARD_CAPTION && it.offset <= 0 && it.offset + it.size > 0
                }
                if (pin == null) 0f else (pin.offset + pin.size).toFloat()
            }
        }
        val edges = remember(state) { CardEdges { captionBottom } }
        // One open swipe row per list, closed as soon as the list scrolls.
        val openRow = remember { OpenSwipeRow() }
        LaunchedEffect(state, openRow) {
            snapshotFlow { state.isScrollInProgress }.collect { scrolling -> if (scrolling) openRow.closeAll() }
        }
        CompositionLocalProvider(LocalCardEdges provides edges, LocalOpenSwipeRow provides openRow) {
            LazyColumn(
                state = state,
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + navigationBar),
                // A plain rectangle: the rounded corners are painted over it below, which costs
                // nothing while scrolling, where clipping to a rounded outline would mask the whole
                // list on every frame.
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = statusBar + BAR_HEIGHT)
                    .clipToBounds(),
            ) {
                if (!hero) {
                    item(key = "large-header", contentType = "large-header") {
                        Spacer(Modifier.fillMaxWidth().height(titleArea))
                    }
                }
                content()
            }
        }
        // Overlay only the exposed top. The rows still draw their own sides and bottom.
        val page = MaterialTheme.colorScheme.background
        val colors = LocalEdgeColors.current
        Spacer(
            Modifier
                .matchParentSize()
                .padding(top = statusBar + BAR_HEIGHT)
                .drawWithCache {
                    val margin = CARD_MARGIN.roundToPx().toFloat()
                    val radius = CARD_RADIUS.toPx()
                    val stroke = Stroke(width = ShineEdgeWidth.toPx().coerceAtLeast(1f))
                    val brush = rimBrush(true, colors)
                    val mask = Path()
                    val rim = Path()
                    onDrawBehind {
                        val cut = edges.cutRadius
                        val y = captionBottom
                        if (cut == 0f && y > 0f) return@onDrawBehind
                        translate(top = y) {
                            drawPath(mask.setCardTopEdge(size.width, margin, if (cut > 0f) cut else radius), page)
                            if (cut > stroke.width / 2f) {
                                drawPath(
                                    rim.setTopRim(size.width, margin, cut, stroke.width / 2f),
                                    brush,
                                    style = stroke,
                                )
                            }
                        }
                    }
                },
        )

        if (!hero) {
            Column(
                Modifier
                    .padding(
                        top = statusBar + titleTop + if (barOnTop) BAR_HEIGHT else 0.dp,
                        start = startLarge,
                        end = TITLE_END,
                    )
                    .graphicsLayer {
                        if (twoLines) {
                            // Scrolls away with the page, fading, while the bar's title fades in.
                            translationY = -collapse * titleAreaPx
                            alpha = 1f - (collapse * 1.6f).coerceAtMost(1f)
                            return@graphicsLayer
                        }
                        // Large position → the bar's centre, shrinking about the text's start.
                        val barCentre = (BAR_HEIGHT.toPx() - lineHeight.toPx() * scaleSmall) / 2f
                        val start = titleTop.toPx() + if (barOnTop) BAR_HEIGHT.toPx() else 0f
                        translationY = lerp(0f, barCentre - start, collapse)
                        val shift = lerp(0f, (startSmall - startLarge).toPx(), collapse)
                        translationX = if (rtl) -shift else shift
                        val scale = lerp(1f, scaleSmall, collapse)
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
                    },
            ) {
                // A title that changes (a number resolving to a name) cross-fades.
                AnimatedContent(
                    targetState = title,
                    transitionSpec = {
                        fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) using
                            SizeTransform(clip = false)
                    },
                    label = "title",
                ) { text ->
                    Text(
                        text = text,
                        style = titleStyle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                // The last subtitle stays drawn while it fades and folds away.
                var shownSubtitle by remember { mutableStateOf(subtitle) }
                if (subtitle != null) shownSubtitle = subtitle
                AnimatedVisibility(
                    visible = subtitle != null,
                    enter = expandVertically(ParloMotion.gentle()) + fadeIn(ParloMotion.standard()),
                    exit = shrinkVertically(ParloMotion.gentle()) + fadeOut(ParloMotion.standard()),
                ) {
                    AnimatedContent(
                        targetState = shownSubtitle.orEmpty(),
                        transitionSpec = {
                            fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard())
                        },
                        label = "subtitle",
                    ) { text ->
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.graphicsLayer { alpha = 1f - (collapse * 2f).coerceAtMost(1f) },
                        )
                    }
                }
            }
        }

        // The bar sits under the title and rides up with the scroll until it reaches the top.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, if (barOnTop) 0 else ((1f - collapse) * titleAreaPx).roundToInt()) }
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(BAR_HEIGHT)
                .padding(start = 4.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navigationIcon?.invoke()
            if (twoLines) {
                // The bar's own title, for long titles that can't morph into it.
                Text(
                    text = title,
                    style = titleStyle.copy(fontSize = SMALL_TITLE_SIZE.sp, lineHeight = (SMALL_TITLE_SIZE + 6).sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = if (navigationIcon != null) 8.dp else ParloSpacing.textStart - 4.dp)
                        .graphicsLayer { alpha = ((collapse - 0.6f) * 2.5f).coerceIn(0f, 1f) }
                        .clearAndSetSemantics {},
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            actions()
        }
    }
}

private val BAR_HEIGHT = 56.dp
private val TITLE_TOP = 20.dp
private val TITLE_TOP_UNDER_BAR = 4.dp

/** Where the bar's title starts after a 48 dp back button: 4 + 48 + 8. */
private val BAR_TITLE_START_WITH_BACK = 60.dp

/** Room kept for up to three 48 dp action buttons at the bar's end. */
private val BAR_ACTIONS_ROOM = 152.dp
private val TITLE_START = ParloSpacing.textStart
private val TITLE_END = ParloSpacing.textStart
private val TITLE_BOTTOM = 16.dp
private const val SMALL_TITLE_SIZE = 20f

/**
 * What lies outside the list's rounded top edge: the top [radius] band beyond the cards' [margin]
 * on both sides, with a rounded corner cut into it at each margin, matching the top of a card at
 * the list's edge. Painted in the page colour over the list.
 */
private fun Path.setCardTopEdge(width: Float, margin: Float, radius: Float): Path = apply {
    rewind()
    if (radius <= 0f) return@apply
    moveTo(0f, 0f)
    lineTo(margin + radius, 0f)
    arcTo(Rect(margin, 0f, margin + radius * 2, radius * 2), 270f, -90f, false)
    lineTo(0f, radius)
    close()
    moveTo(width, 0f)
    lineTo(width - margin - radius, 0f)
    arcTo(Rect(width - margin - radius * 2, 0f, width - margin, radius * 2), 270f, 90f, false)
    lineTo(width, radius)
    close()
}

private fun Path.setTopRim(width: Float, margin: Float, radius: Float, inset: Float): Path = apply {
    rewind()
    val left = margin + radius
    val right = width - left
    val r = radius - inset
    arcTo(Rect(left - r, inset, left + r, radius + r), 180f, 90f, true)
    lineTo(right, inset)
    arcTo(Rect(right - r, inset, right + r, radius + r), 270f, 90f, false)
}

internal val SECTION_TOP = 16.dp
internal val SECTION_BOTTOM = 8.dp

/** A small caption above a group of rows. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, compact: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = if (compact) 1 else Int.MAX_VALUE,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .padding(horizontal = ParloSpacing.textStart)
            .then(if (compact) Modifier else Modifier.padding(top = SECTION_TOP, bottom = SECTION_BOTTOM))
            .semantics { heading() },
    )
}

/**
 * The top of a details page, as One UI draws it: a large centred picture, the name under it and
 * a line of detail, all centred. Use it as the first item of a [LargeHeaderList] with `hero`.
 */
@Composable
fun HeroHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    /** Long-pressing the title runs this (copying a number, say), with a haptic; [longPressLabel] names it for TalkBack. */
    onTitleLongPress: (() -> Unit)? = null,
    onSubtitleLongPress: (() -> Unit)? = null,
    longPressLabel: String? = null,
    picture: @Composable () -> Unit,
) {
    Column(
        modifier.fillMaxWidth().padding(start = TITLE_START, end = TITLE_START, top = 8.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        picture()
        AnimatedContent(
            targetState = title,
            transitionSpec = {
                fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) using
                    SizeTransform(clip = false)
            },
            label = "hero title",
        ) { text ->
            Text(
                text = text,
                style = ParloThemeExtras.typography.headerTitle,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(top = 16.dp)
                    .pressable(
                        onClick = null,
                        onLongClick = onTitleLongPress,
                        role = null,
                        onLongClickLabel = longPressLabel,
                    )
                    .semantics { heading() },
            )
        }
        AnimatedVisibility(
            visible = subtitle != null,
            enter = expandVertically(ParloMotion.gentle()) + fadeIn(ParloMotion.standard()),
            exit = shrinkVertically(ParloMotion.gentle()) + fadeOut(ParloMotion.standard()),
        ) {
            Text(
                text = subtitle.orEmpty(),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .pressable(
                        onClick = null,
                        onLongClick = onSubtitleLongPress,
                        role = null,
                        onLongClickLabel = longPressLabel,
                    ),
            )
        }
    }
}

/** How far a hero page scrolls before its bar title has fully faded in. */
private val HERO_COLLAPSE = 180.dp
