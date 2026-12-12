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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import kotlinx.coroutines.flow.filter

/**
 * A screen with a large title that becomes the top bar's title as the list scrolls.
 *
 * The title is one piece of text: scrolling moves it from its large position under the bar into
 * the bar and shrinks it on the way, so the eye can follow it. When scrolling stops halfway,
 * the header settles fully open or fully closed. [actions] stay in the bar at all times.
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
    val titleArea = lineHeight + 20.dp + if (subtitle != null) subtitleHeight else 0.dp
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
            .collect {
                if (state.firstVisibleItemIndex == 0) {
                    val offset = state.firstVisibleItemScrollOffset.toFloat()
                    if (offset > 0f && offset < titleAreaPx) {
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
    val startLarge = 24.dp
    val startSmall = if (navigationIcon != null) 60.dp else 20.dp
    val scaleSmall = SMALL_TITLE_SIZE / LARGE_TITLE_SIZE

    Box(modifier.fillMaxSize()) {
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

        // The bar: solid once the title has moved in, so content scrolls under a clean edge.
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(statusBar + BAR_HEIGHT)
                    .graphicsLayer { alpha = collapse }
                    .background(MaterialTheme.colorScheme.background),
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.graphicsLayer { alpha = ((collapse - 0.8f) * 5f).coerceIn(0f, 1f) },
            )
        }

        Column(
            Modifier
                .padding(top = statusBar + BAR_HEIGHT + 4.dp, start = startLarge, end = 24.dp)
                .graphicsLayer {
                    // Large position → bar position, shrinking about the text's start.
                    // Moving up by the title area's offset plus centring the small line in the bar.
                    val barCentre = (BAR_HEIGHT.toPx() - lineHeight.toPx() * scaleSmall) / 2f
                    translationY = lerp(0f, barCentre - (BAR_HEIGHT + 4.dp).toPx(), collapse)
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(BAR_HEIGHT)
                .padding(start = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navigationIcon?.invoke()
            Spacer(Modifier.weight(1f))
            actions()
        }
    }
}

private val BAR_HEIGHT = 56.dp
private const val LARGE_TITLE_SIZE = 34f
private const val SMALL_TITLE_SIZE = 20f

/** A small caption above a group of rows. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .padding(start = 32.dp, end = 32.dp, top = 20.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}
