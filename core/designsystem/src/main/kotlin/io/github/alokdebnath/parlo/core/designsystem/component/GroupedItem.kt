package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
 * Adds a One UI card of [rows] to a lazy list, with an optional caption above it, dividers
 * between rows and a gap below it, so consecutive cards never touch.
 */
fun LazyListScope.cardGroup(key: String, header: String? = null, rows: List<@Composable () -> Unit>) {
    if (rows.isEmpty()) return
    if (header != null) item(key = "$key-header") { SectionHeader(header) }
    rows.forEachIndexed { index, row ->
        item(key = "$key-$index") {
            Column(Modifier.groupedItem(index, rows.size)) {
                row()
                if (index < rows.size - 1) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 20.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
    item(key = "$key-gap") { Spacer(Modifier.height(CARD_GAP)) }
}

private val CARD_GAP = 12.dp
