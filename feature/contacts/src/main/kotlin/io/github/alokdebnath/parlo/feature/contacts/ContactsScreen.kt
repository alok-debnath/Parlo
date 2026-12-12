package io.github.alokdebnath.parlo.feature.contacts

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import kotlinx.serialization.Serializable

@Serializable
data object ContactsKey : NavKey

@Composable
fun ContactsScreen(modifier: Modifier = Modifier) {
    EmptyState(
        icon = Icons.Filled.Contacts,
        title = stringResource(R.string.feature_contacts_empty_title),
        message = stringResource(R.string.feature_contacts_empty_message),
        modifier = modifier,
    )
}
