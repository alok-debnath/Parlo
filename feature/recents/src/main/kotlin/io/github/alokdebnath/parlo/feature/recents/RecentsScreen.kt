package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import kotlinx.serialization.Serializable

@Serializable
data object RecentsKey : NavKey

@Composable
fun RecentsScreen(modifier: Modifier = Modifier) {
    EmptyState(
        icon = Icons.Filled.History,
        title = stringResource(R.string.feature_recents_empty_title),
        message = stringResource(R.string.feature_recents_empty_message),
        modifier = modifier,
    )
}
