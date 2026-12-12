package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter

/**
 * A screen with One UI's extended app bar: a large title at the top, the bar (back button and
 * actions) under it, then the content. Scrolling slides the bar up to the top and moves the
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
    content: LazyListScope.() -> Unit,
) {
    val density = LocalDensity.current
    val titleStyle = ParloThemeExtras.typography.headerTitle
    // Sizes follow the title's own line height, so large font settings still fit.
    val lineHeight = with(density) { titleStyle.lineHeight.toDp() }
    val subtitleHeight = with(density) { MaterialTheme.typography.bodyMedium.lineHeight.toDp() }
    val titleArea = TITLE_TOP + lineHeight + TITLE_BOTTOM + if (subtitle != null) subtitleHeight else 0.dp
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
                        // A list too short to scroll the title away springs back open instead.
                        val forward = offset > titleAreaPx / 2 && state.canScrollForward
                        state.animateScrollBy(if (forward) titleAreaPx - offset else -offset)
                    }
                }
            }
    }

    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val startLarge = ParloSpacing.textStart
    val startSmall = if (navigationIcon != null) 60.dp else ParloSpacing.textStart
    val scaleSmall = SMALL_TITLE_SIZE / LARGE_TITLE_SIZE

    // Opaque, so screens never show through each other while they slide.
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(
                top = statusBar + BAR_HEIGHT,
                bottom = contentPadding.calculateBottomPadding() + navigationBar,
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "large-header", contentType = "large-header") {
                Spacer(Modifier.fillMaxWidth().height(titleArea))
            }
            content()
        }

        // Solid behind the bar once it reaches the top, so content scrolls under a clean edge.
        Box(
            Modifier
                .fillMaxWidth()
                .height(statusBar + BAR_HEIGHT)
                .graphicsLayer { alpha = ((collapse - 0.6f) * 2.5f).coerceIn(0f, 1f) }
                .background(MaterialTheme.colorScheme.background),
        )

        Column(
            Modifier
                .padding(top = statusBar + TITLE_TOP, start = startLarge, end = ParloSpacing.textStart)
                .graphicsLayer {
                    // Large position → the bar's centre, shrinking about the text's start.
                    val barCentre = (BAR_HEIGHT.toPx() - lineHeight.toPx() * scaleSmall) / 2f
                    translationY = lerp(0f, barCentre - TITLE_TOP.toPx(), collapse)
                    val shift = lerp(0f, (startSmall - startLarge).toPx(), collapse)
                    translationX = if (rtl) -shift else shift
                    val scale = lerp(1f, scaleSmall, collapse)
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
                },
        ) {
            Text(
                text = title,
                style = titleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer { alpha = 1f - (collapse * 2f).coerceAtMost(1f) },
                )
            }
        }

        // The bar sits under the title and rides up with the scroll until it reaches the top.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, ((1f - collapse) * titleAreaPx).roundToInt()) }
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(BAR_HEIGHT)
                .padding(start = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navigationIcon?.invoke()
            Spacer(Modifier.weight(1f))
            actions()
        }
    }
}

private val BAR_HEIGHT = 56.dp
private val TITLE_TOP = 20.dp
private val TITLE_BOTTOM = 4.dp
private const val LARGE_TITLE_SIZE = 32f
private const val SMALL_TITLE_SIZE = 20f

/** A small caption above a group of rows. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .padding(start = ParloSpacing.textStart, end = ParloSpacing.textStart, top = 16.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}
