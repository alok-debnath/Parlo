package io.github.alokdebnath.parlo.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.chrisbanes.haze.rememberHazeState
import io.github.alokdebnath.parlo.core.designsystem.component.LocalGlassState
import io.github.alokdebnath.parlo.core.designsystem.component.glass
import io.github.alokdebnath.parlo.feature.contacts.ContactsKey
import io.github.alokdebnath.parlo.feature.contacts.ContactsScreen
import io.github.alokdebnath.parlo.feature.dialer.DialerKey
import io.github.alokdebnath.parlo.feature.dialer.DialerScreen
import io.github.alokdebnath.parlo.feature.recents.CallDetailsKey
import io.github.alokdebnath.parlo.feature.recents.CallDetailsScreen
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
    val backStack = rememberNavBackStack(DialerKey())
    val glass = rememberHazeState()

    LaunchedEffect(pendingDestination) {
        when (pendingDestination) {
            is StartDestination.Keypad -> backStack.showTopLevel(DialerKey(pendingDestination.number))
            StartDestination.Recents -> backStack.showTopLevel(RecentsKey)
            null -> return@LaunchedEffect
        }
        onDestinationConsumed()
    }

    val openSettings: () -> Unit = { backStack.add(SettingsKey) }
    val goBack: () -> Unit = { if (backStack.size > 1) backStack.removeLastOrNull() }

    CompositionLocalProvider(LocalGlassState provides glass) {
        Box(Modifier.fillMaxSize()) {
            NavDisplay(
                backStack = backStack,
                onBack = goBack,
                modifier = Modifier.fillMaxSize(),
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                entryProvider = entryProvider {
                    entry<DialerKey> { key ->
                        DialerScreen(initialNumber = key.initialNumber, onOpenSettings = openSettings)
                    }
                    entry<RecentsKey> {
                        RecentsScreen(
                            onOpenDetails = { number ->
                                backStack.add(CallDetailsKey(number))
                                Unit
                            },
                            onOpenSettings = openSettings,
                        )
                    }
                    entry<CallDetailsKey> { key -> CallDetailsScreen(number = key.number, onBack = goBack) }
                    entry<ContactsKey> { ContactsScreen() }
                    entry<RecordingsKey> { RecordingsScreen() }
                    entry<SettingsKey> { SettingsScreen() }
                },
            )

            val current = TopLevelDestination.of(backStack.lastOrNull())
            if (current != null) {
                BottomTabs(
                    current = current,
                    onSelect = { backStack.showTopLevel(it.key) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

@Composable
private fun BottomTabs(
    current: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationBar(
        modifier = modifier.glass(),
        containerColor = Color.Transparent,
        tonalElevation = androidx.compose.ui.unit.Dp.Hairline,
    ) {
        TopLevelDestination.entries.forEach { destination ->
            NavigationBarItem(
                selected = destination == current,
                onClick = { onSelect(destination) },
                icon = { Icon(destination.icon, contentDescription = null) },
                label = { Text(stringResource(destination.label)) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
            )
        }
    }
}

/** Tabs replace the whole stack, so Back from any tab leaves the app. */
private fun NavBackStack<NavKey>.showTopLevel(key: NavKey) {
    if (size == 1 && lastOrNull() == key) return
    clear()
    add(key)
}
