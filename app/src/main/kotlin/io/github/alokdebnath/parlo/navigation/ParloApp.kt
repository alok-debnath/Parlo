package io.github.alokdebnath.parlo.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import io.github.alokdebnath.parlo.feature.contacts.ContactsKey
import io.github.alokdebnath.parlo.feature.contacts.ContactsScreen
import io.github.alokdebnath.parlo.feature.dialer.DialerKey
import io.github.alokdebnath.parlo.feature.dialer.DialerScreen
import io.github.alokdebnath.parlo.feature.recents.RecentsKey
import io.github.alokdebnath.parlo.feature.recents.RecentsScreen
import io.github.alokdebnath.parlo.feature.recordings.RecordingsKey
import io.github.alokdebnath.parlo.feature.recordings.RecordingsScreen
import io.github.alokdebnath.parlo.feature.settings.SettingsKey
import io.github.alokdebnath.parlo.feature.settings.SettingsScreen

/** Where an intent asked the app to open. */
sealed interface StartDestination {
    data class Keypad(val number: String) : StartDestination
    data object Recents : StartDestination
}

@Composable
fun ParloApp(pendingDestination: StartDestination?, onDestinationConsumed: () -> Unit) {
    val backStack = rememberNavBackStack(RecentsKey)

    LaunchedEffect(pendingDestination) {
        when (pendingDestination) {
            is StartDestination.Keypad -> backStack.showTopLevel(DialerKey(pendingDestination.number))
            StartDestination.Recents -> backStack.showTopLevel(RecentsKey)
            null -> return@LaunchedEffect
        }
        onDestinationConsumed()
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = destination.matches(backStack.lastOrNull()),
                        onClick = { backStack.showTopLevel(destination.key) },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(stringResource(destination.label)) },
                    )
                }
            }
        },
    ) { padding ->
        NavDisplay(
            backStack = backStack,
            onBack = { backStack.removeLastOrNull() },
            modifier = Modifier.padding(padding),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = entryProvider {
                entry<RecentsKey> { RecentsScreen() }
                entry<ContactsKey> { ContactsScreen() }
                entry<DialerKey> { key -> DialerScreen(initialNumber = key.initialNumber) }
                entry<RecordingsKey> { RecordingsScreen() }
                entry<SettingsKey> { SettingsScreen() }
            },
        )
    }
}

/** Tabs replace the whole stack, so Back from any tab leaves the app. */
private fun NavBackStack<NavKey>.showTopLevel(key: NavKey) {
    if (lastOrNull() == key) return
    clear()
    add(key)
}
