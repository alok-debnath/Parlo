package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing

/**
 * A card of quiet placeholder rows shown while a list loads, so the page has its shape at once
 * and the real rows fade in over it instead of popping onto an empty screen.
 */
fun LazyListScope.skeletonCard(key: String, rows: Int = SKELETON_ROWS, caption: Boolean = false) {
    // A list whose cards sit under captions reserves the caption's room too, so the real list
    // lands exactly where the placeholder was.
    if (caption) {
        item(key = "$key-caption", contentType = "skeleton caption") {
            // Room only; TalkBack skips it (the first row says the list is loading).
            Box(Modifier.clearAndSetSemantics {}) { SectionHeader("\u00A0") }
        }
    }
    items(rows, key = { "$key-$it" }, contentType = { "skeleton" }) { index ->
        val loading = stringResource(R.string.core_designsystem_loading)
        // The first placeholder tells TalkBack the list is loading; the rest stay silent.
        val semantics = if (index == 0) {
            Modifier.clearAndSetSemantics {
                contentDescription = loading
                liveRegion = LiveRegionMode.Polite
            }
        } else {
            Modifier.clearAndSetSemantics {}
        }
        Box(Modifier.animateItem().groupedItem(index, rows).then(semantics)) {
            SkeletonRow(widthFraction = SKELETON_WIDTHS[index % SKELETON_WIDTHS.size])
        }
    }
}

@Composable
private fun SkeletonRow(widthFraction: Float) {
    val pulse = rememberInfiniteTransition(label = "skeleton")
    val alpha = pulse.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS), RepeatMode.Reverse),
        label = "skeleton alpha",
    )
    val shade = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha.value }
            .padding(horizontal = ParloSpacing.rowInset, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(22.dp).background(shade, CircleShape))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth(widthFraction).height(14.dp).background(shade, RoundedCornerShape(7.dp)))
            Box(Modifier.fillMaxWidth(widthFraction * 0.6f).height(11.dp).background(shade, RoundedCornerShape(6.dp)))
        }
    }
}

private const val SKELETON_ROWS = 7
private const val PULSE_MILLIS = 900
private val SKELETON_WIDTHS = floatArrayOf(0.55f, 0.42f, 0.62f, 0.48f, 0.38f, 0.58f, 0.45f)
