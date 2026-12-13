package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn

/** A centred icon, title and message, for screens with nothing to show yet. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String?,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The icon sits in a soft tonal circle, as One UI's empty pages do.
        Box(
            Modifier
                .padding(bottom = 4.dp)
                .size(80.dp)
                .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Page), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
            textAlign = TextAlign.Center,
        )
        if (!message.isNullOrEmpty()) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        action?.invoke()
    }
}

/**
 * A whole page that is just an [EmptyState] (asking for a permission, say) under the page's normal
 * large title, so it reads as the same screen it will become once allowed.
 */
@Composable
fun EmptyPage(
    title: String,
    icon: ImageVector,
    heading: String,
    message: String?,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    LargeHeaderList(title = title, modifier = modifier) {
        item(key = "empty-page", contentType = "empty") {
            EmptyState(
                icon = icon,
                title = heading,
                message = message,
                action = action,
                modifier = Modifier.fillParentMaxHeight(EMPTY_PAGE_HEIGHT),
            )
        }
    }
}

private const val EMPTY_PAGE_HEIGHT = 0.7f
