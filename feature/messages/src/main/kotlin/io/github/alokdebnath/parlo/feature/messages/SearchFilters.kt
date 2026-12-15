package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn

private fun SearchFilter.icon(): ImageVector = when (this) {
    SearchFilter.Unread -> ParloIcons.EnvelopeSimple
    SearchFilter.Known -> ParloIcons.AddressBook
    SearchFilter.Unknown -> ParloIcons.User
    SearchFilter.Starred -> ParloIcons.Star
    SearchFilter.Images -> ParloIcons.Gallery
    SearchFilter.Videos -> ParloIcons.Play
    SearchFilter.Links -> ParloIcons.ArrowSquareOut
    SearchFilter.Places -> ParloIcons.Pin
}

@Composable
private fun SearchFilter.label(): String = stringResource(
    when (this) {
        SearchFilter.Unread -> R.string.feature_messages_search_filter_unread
        SearchFilter.Known -> R.string.feature_messages_search_filter_known
        SearchFilter.Unknown -> R.string.feature_messages_search_filter_unknown
        SearchFilter.Starred -> R.string.feature_messages_search_filter_starred
        SearchFilter.Images -> R.string.feature_messages_search_filter_images
        SearchFilter.Videos -> R.string.feature_messages_search_filter_videos
        SearchFilter.Links -> R.string.feature_messages_search_filter_links
        SearchFilter.Places -> R.string.feature_messages_search_filter_places
    },
)

/** The applied filters as removable chips, then the ones on offer as a two-column grid (while nothing is typed). */
internal fun LazyListScope.searchFilterItems(
    applied: Set<SearchFilter>,
    offered: List<SearchFilter>,
    showOffered: Boolean,
    onApply: (SearchFilter) -> Unit,
    onRemove: (SearchFilter) -> Unit,
) {
    if (applied.isNotEmpty()) {
        item(key = "search-applied", contentType = "search-applied") {
            LazyRow(
                Modifier.fillMaxWidth().animateItem(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(applied.toList(), key = { it.name }) { filter ->
                    AppliedChip(filter, onClick = { onRemove(filter) }, Modifier.animateItem())
                }
            }
        }
    }
    if (showOffered) {
        offered.chunked(2).forEach { row ->
            item(key = "search-offer-${row.first().name}", contentType = "search-offer") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).animateItem(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { filter -> OfferedChip(filter, { onApply(filter) }, Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun OfferedChip(filter: SearchFilter, onClick: () -> Unit, modifier: Modifier) {
    val label = filter.label()
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Page))
            .pressable(onClick = onClick, pressedScale = PressScale.Button)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(filter.icon(), contentDescription = null, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AppliedChip(filter: SearchFilter, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val label = filter.label()
    val remove = stringResource(R.string.feature_messages_search_filter_remove, label)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.primary)
            .pressable(onClick = onClick, pressedScale = PressScale.Button)
            .semantics { contentDescription = remove }
            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(filter.icon(), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = colors.onPrimary)
        Icon(ParloIcons.X, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
    }
}
