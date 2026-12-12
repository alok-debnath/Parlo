package io.github.alokdebnath.parlo.feature.recordings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import kotlinx.serialization.Serializable

@Serializable
data object RecordingsKey : NavKey

@Composable
fun RecordingsScreen(modifier: Modifier = Modifier, viewModel: RecordingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    when (val current = state) {
        RecordingsUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is RecordingsUiState.Loaded -> if (current.recordings.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.GraphicEq,
                title = stringResource(R.string.feature_recordings_empty_title),
                message = stringResource(R.string.feature_recordings_empty_message),
                modifier = modifier,
            )
        } else {
            LazyColumn(modifier.fillMaxSize()) {
                items(current.recordings, key = { it.id }) { recording ->
                    ListItem(supportingContent = { Text(recording.duration.toString()) }) {
                        Text(recording.contactName ?: recording.phoneNumber)
                    }
                }
            }
        }
    }
}
