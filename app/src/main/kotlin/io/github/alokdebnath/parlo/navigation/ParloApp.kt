package io.github.alokdebnath.parlo.navigation

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.rememberNavigationEventState
import androidx.navigation3.scene.rememberSceneState
import androidx.navigation3.ui.NavDisplay
import io.github.alokdebnath.parlo.core.designsystem.component.HazeStateHost
import io.github.alokdebnath.parlo.core.designsystem.component.LocalMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.LocalTabBarState
import io.github.alokdebnath.parlo.core.designsystem.component.MessageHostState
import io.github.alokdebnath.parlo.core.designsystem.component.TabBarState
import io.github.alokdebnath.parlo.core.designsystem.component.frostSource
import io.github.alokdebnath.parlo.core.designsystem.motion.LocalSharedScreens
import io.github.alokdebnath.parlo.feature.contacts.ContactDetailsKey
import io.github.alokdebnath.parlo.feature.contacts.ContactsKey
import io.github.alokdebnath.parlo.feature.dialer.DialerKey
import io.github.alokdebnath.parlo.feature.messages.ConversationKey
import io.github.alokdebnath.parlo.feature.messages.MessagesKey
import io.github.alokdebnath.parlo.feature.messages.NewConversationKey
import io.github.alokdebnath.parlo.feature.onboarding.OnboardingKey
import io.github.alokdebnath.parlo.feature.recents.RecentsKey
import kotlin.coroutines.cancellation.CancellationException

/**
 * The app's screens. [showSetup] starts on the first-run setup instead; it is only read when the
 * app starts fresh, as a restored app comes back to the screens it had.
 *
 * With [separateMessages] the messages are an app of their own: [messagesOnly] is then that app,
 * which has no tabs, and otherwise this is the phone app without its Messages tab.
 */
@Composable
fun ParloApp(
    pendingDestination: StartDestination?,
    onDestinationConsumed: () -> Unit,
    showSetup: Boolean = false,
    separateMessages: Boolean = false,
    messagesOnly: Boolean = false,
) {
    // The screen Back ends on before it leaves the app.
    val home: NavKey = if (messagesOnly) MessagesKey else RecentsKey
    // Opened for a tab (a tel: link, the Contacts icon), the app starts on it rather than
    // showing Recents for a frame first.
    val startKey = remember {
        when {
            showSetup -> OnboardingKey
            pendingDestination is StartDestination.Keypad -> DialerKey(pendingDestination.number)
            pendingDestination == StartDestination.Contacts -> ContactsKey
            pendingDestination == StartDestination.Messages -> MessagesKey
            else -> home
        }
    }
    val backStack = rememberNavBackStack(startKey)
    // A keypad another app opened (to dial a number) goes back to that app, not to Recents.
    var keypadFromOutside by rememberSaveable { mutableStateOf(pendingDestination is StartDestination.Keypad) }

    LaunchedEffect(pendingDestination) {
        // During the setup a tab asked for (by the Contacts icon, say) is let go: the setup ends on Recents.
        if (pendingDestination.isTab() && backStack.lastOrNull() is OnboardingKey) {
            onDestinationConsumed()
            return@LaunchedEffect
        }
        when (pendingDestination) {
            is StartDestination.Keypad -> {
                keypadFromOutside = true
                backStack.showTopLevel(DialerKey(pendingDestination.number))
            }

            StartDestination.Recents -> backStack.showTopLevel(RecentsKey)

            StartDestination.Contacts -> backStack.showTopLevel(ContactsKey)

            StartDestination.Messages -> backStack.showTopLevel(MessagesKey)

            // Over the Messages tab, so Back from the conversation lands on the list.
            is StartDestination.Conversation -> {
                val conversation = ConversationKey(pendingDestination.threadId, pendingDestination.draft)
                if ((backStack.lastOrNull() as? ConversationKey)?.threadId != conversation.threadId) {
                    backStack.showTopLevel(MessagesKey)
                    backStack.add(conversation)
                }
            }

            is StartDestination.NewMessage -> {
                backStack.showTopLevel(MessagesKey)
                backStack.add(NewConversationKey(pendingDestination.draft, pendingDestination.attachments))
            }

            is StartDestination.ViewContact -> backStack.add(ContactDetailsKey(pendingDestination.contactId))

            is StartDestination.EditContact -> backStack.add(pendingDestination.key)

            StartDestination.RecorderSettings -> backStack.openRecorderSettings()

            null -> return@LaunchedEffect
        }
        onDestinationConsumed()
    }

    // Turned on while the settings are open over the Messages tab: that tab is gone from under them.
    LaunchedEffect(separateMessages) {
        if (separateMessages && !messagesOnly && backStack.size > 1 && backStack.first() is MessagesKey) {
            backStack[0] = RecentsKey
        }
    }

    val goBack: () -> Unit = { if (backStack.size > 1) backStack.removeLastOrNull() }
    // Back from another tab goes home before leaving the app.
    val top = backStack.lastOrNull()
    // Only a switch to another tab ends "opened by another app"; a page pushed over the keypad
    // (settings, a contact) keeps it, so Back still returns to that app.
    LaunchedEffect(top) { if (top is RecentsKey || top is ContactsKey || top is MessagesKey) keypadFromOutside = false }
    // Back on the setup's first page leaves the app, and the setup shows again next time.
    BackHandler(
        enabled = backStack.size == 1 && top != home && top !is OnboardingKey && !keypadFromOutside,
    ) {
        backStack.showTopLevel(home)
    }
    val settingsNavigator = rememberSettingsNavigator(backStack, goBack)
    val contactsNavigator = rememberContactsNavigator(backStack, goBack)

    // A Surface, not a plain background, so text that sets no colour follows the theme
    // (onBackground) instead of defaulting to black.
    val tabBar = remember { TabBarState() }
    val tabs = remember(separateMessages, messagesOnly) {
        if (messagesOnly) emptyList() else TopLevelDestination.tabs(separateMessages)
    }
    val gestureScope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val pageShift = remember(density) { with(density) { ScreenTransitions.SHIFT.roundToPx() } }
    val back = remember(gestureScope, view, density) {
        CrossActivityBack(gestureScope, cornerRadius = { view.windowCornerRadius(density) })
    }
    val messages = remember { MessageHostState() }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalTabBarState provides tabBar, LocalMessenger provides messages) {
            HazeStateHost(Modifier.fillMaxSize()) {
                SharedTransitionLayout {
                    CompositionLocalProvider(LocalSharedScreens provides this) {
                        // The back stack's screens, each decorated, and the scene showing them. The
                        // back gesture is tracked here rather than by NavDisplay (see CrossActivityBack).
                        val entries = rememberDecoratedNavEntries(
                            backStack = backStack,
                            entryDecorators = listOf(
                                rememberSaveableStateHolderNavEntryDecorator(),
                                rememberViewModelStoreNavEntryDecorator(),
                                rememberScreenCardDecorator(back),
                            ),
                            entryProvider = entryProvider {
                                parloEntries(backStack, goBack, contactsNavigator, settingsNavigator)
                            },
                        )
                        val sceneStrategies = remember(back) { listOf(ScreenStackSceneStrategy<NavKey>(back)) }
                        val sceneState = rememberSceneState(entries, sceneStrategies, onBack = goBack)
                        val scene by rememberUpdatedState(sceneState.currentScene)
                        // A gesture lets go if the screen it is moving is replaced under it.
                        LaunchedEffect(sceneState.currentScene.key) { back.onTopChanged(sceneState.currentScene.key) }
                        PredictiveBackHandler(
                            enabled = sceneState.currentScene.previousEntries.isNotEmpty(),
                        ) { events ->
                            val closing = scene.key
                            val entering = scene.previousEntries.lastOrNull()?.contentKey
                            back.prepare()
                            try {
                                events.collect { event -> back.move(event, closing, entering) }
                            } catch (cancelled: CancellationException) {
                                back.cancel()
                                throw cancelled
                            }
                            back.complete(pop = goBack)
                        }
                        NavDisplay(
                            sceneState = sceneState,
                            // Never handed a gesture, so NavDisplay only ever plays whole transitions.
                            navigationEventState = rememberNavigationEventState(sceneState),
                            // Only the screens are blurred behind the tab bar and the menus, never
                            // the bars themselves.
                            modifier = Modifier.fillMaxSize().frostSource(),
                            transitionSpec = { ScreenTransitions.push(pageShift) },
                            popTransitionSpec = {
                                if (back.isLeaving(initialState.key)) {
                                    ScreenTransitions.afterGesture
                                } else {
                                    ScreenTransitions.pop(pageShift)
                                }
                            },
                        )
                    }
                }

                TabBarOverlay(backStack, tabs, messages, pageShift)
            }
        }
    }
}
