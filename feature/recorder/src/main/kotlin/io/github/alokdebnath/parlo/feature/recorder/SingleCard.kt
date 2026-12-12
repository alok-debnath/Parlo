package io.github.alokdebnath.parlo.feature.recorder

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem

/**
 * A one-item card in the same shape, margins and gap as a `cardGroup`, for content that is not
 * a list of rows (a notice, a slider group, a text box). It eases in, out and aside like rows do.
 */
internal fun LazyListScope.singleCard(key: String, content: @Composable ColumnScope.() -> Unit) {
    item(key = key, contentType = CARD_END) {
        Column(
            Modifier
                .animateItem()
                .padding(bottom = 16.dp)
                .groupedItem(roundTop = true, roundBottom = true),
            content = content,
        )
    }
}
