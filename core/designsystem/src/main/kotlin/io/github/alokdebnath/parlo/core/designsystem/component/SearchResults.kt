package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion

/**
 * The line above in-place search results ("3 results"). It eases in with the first result and
 * cross-fades as the count changes, and keeps its width so the line never shrinks to its text.
 */
fun LazyListScope.resultsCaption(key: String, text: String) {
    item(key = key, contentType = "results-caption") {
        AnimatedContent(
            targetState = text,
            transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
            modifier = Modifier.animateItem().fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            label = "results caption",
        ) { shown ->
            SectionHeader(shown, Modifier.fillMaxWidth())
        }
    }
}

/** What in-place search shows when nothing matches: a quiet icon and "No contacts match "x"". */
fun LazyListScope.noResults(key: String, icon: ImageVector, title: String) {
    item(key = key, contentType = "no-results") {
        Box(
            Modifier.animateItem().fillParentMaxHeight(NO_RESULTS_HEIGHT_FRACTION)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            EmptyState(icon = icon, title = title, message = null)
        }
    }
}

private const val NO_RESULTS_HEIGHT_FRACTION = 0.5f
