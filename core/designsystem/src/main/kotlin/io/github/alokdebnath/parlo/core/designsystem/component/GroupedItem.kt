package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/**
 * Draws one row of a One UI card group inside a lazy list: the first row gets rounded top
 * corners, the last row rounded bottom corners, so consecutive rows read as one card.
 */
@Composable
fun Modifier.groupedItem(index: Int, count: Int): Modifier {
    val radius = 26.dp
    val shape = RoundedCornerShape(
        topStart = if (index == 0) radius else 0.dp,
        topEnd = if (index == 0) radius else 0.dp,
        bottomStart = if (index == count - 1) radius else 0.dp,
        bottomEnd = if (index == count - 1) radius else 0.dp,
    )
    return padding(horizontal = 16.dp)
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainer)
}

/**
 * Adds a One UI card of [rows] to a lazy list, with an optional caption above it and dividers
 * between rows.
 */
fun androidx.compose.foundation.lazy.LazyListScope.cardGroup(
    key: String,
    header: String? = null,
    rows: List<@Composable () -> Unit>,
) {
    if (rows.isEmpty()) return
    if (header != null) item(key = "$key-header") { SectionHeader(header) }
    rows.forEachIndexed { index, row ->
        item(key = "$key-$index") {
            androidx.compose.foundation.layout.Column(Modifier.groupedItem(index, rows.size)) {
                row()
                if (index < rows.size - 1) {
                    androidx.compose.material3.HorizontalDivider(
                        modifier = Modifier.padding(start = 20.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}
