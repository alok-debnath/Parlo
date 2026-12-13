package io.github.alokdebnath.parlo.navigation

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.rememberNavigationEventState
import androidx.navigation3.scene.rememberSceneState
import androidx.navigation3.ui.NavDisplay
import io.github.alokdebnath.parlo.core.designsystem.component.FloatingTabBar
import io.github.alokdebnath.parlo.core.designsystem.component.HazeStateHost
import io.github.alokdebnath.parlo.core.designsystem.component.LocalMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.LocalTabBarState
import io.github.alokdebnath.parlo.core.designsystem.component.MessageHost
import io.github.alokdebnath.parlo.core.designsystem.component.MessageHostState
import io.github.alokdebnath.parlo.core.designsystem.component.TabBarState
import io.github.alokdebnath.parlo.core.designsystem.component.TabItem
import io.github.alokdebnath.parlo.core.designsystem.component.frostSource
import io.github.alokdebnath.parlo.core.designsystem.motion.LocalSharedScreens
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.feature.contacts.ContactDetailsKey
import io.github.alokdebnath.parlo.feature.contacts.ContactDetailsScreen
import io.github.alokdebnath.parlo.feature.contacts.ContactDuplicatesKey
import io.github.alokdebnath.parlo.feature.contacts.ContactDuplicatesScreen
import io.github.alokdebnath.parlo.feature.contacts.ContactEditKey
import io.github.alokdebnath.parlo.feature.contacts.ContactEditScreen
import io.github.alokdebnath.parlo.feature.contacts.ContactGroupKey
import io.github.alokdebnath.parlo.feature.contacts.ContactGroupScreen
import io.github.alokdebnath.parlo.feature.contacts.ContactGroupsKey
import io.github.alokdebnath.parlo.feature.contacts.ContactGroupsScreen
import io.github.alokdebnath.parlo.feature.contacts.ContactTrashKey
import io.github.alokdebnath.parlo.feature.contacts.ContactTrashScreen
import io.github.alokdebnath.parlo.feature.contacts.ContactsKey
import io.github.alokdebnath.parlo.feature.contacts.ContactsNavigator
import io.github.alokdebnath.parlo.feature.contacts.ContactsScreen
import io.github.alokdebnath.parlo.feature.contacts.ManageContactsKey
import io.github.alokdebnath.parlo.feature.contacts.ManageContactsScreen
import io.github.alokdebnath.parlo.feature.dialer.DialerKey
import io.github.alokdebnath.parlo.feature.dialer.DialerScreen
import io.github.alokdebnath.parlo.feature.dialer.SpeedDialKey
import io.github.alokdebnath.parlo.feature.dialer.SpeedDialScreen
import io.github.alokdebnath.parlo.feature.incall.CallDesignPreviewKey
import io.github.alokdebnath.parlo.feature.incall.CallDesignPreviewScreen
import io.github.alokdebnath.parlo.feature.onboarding.OnboardingKey
import io.github.alokdebnath.parlo.feature.onboarding.OnboardingScreen
import io.github.alokdebnath.parlo.feature.recents.CallDetailsKey
import io.github.alokdebnath.parlo.feature.recents.CallDetailsScreen
import io.github.alokdebnath.parlo.feature.recents.RecentsKey
import io.github.alokdebnath.parlo.feature.recents.RecentsScreen
import io.github.alokdebnath.parlo.feature.recordings.RecordingsKey
import io.github.alokdebnath.parlo.feature.recordings.RecordingsScreen
import io.github.alokdebnath.parlo.feature.search.SearchKey
import io.github.alokdebnath.parlo.feature.search.SearchScreen
import io.github.alokdebnath.parlo.feature.settings.SettingsKey
import io.github.alokdebnath.parlo.feature.settings.SettingsNavigator
import io.github.alokdebnath.parlo.feature.settings.SettingsPage
import io.github.alokdebnath.parlo.feature.settings.SettingsPageKey
import io.github.alokdebnath.parlo.feature.settings.SettingsPageScreen
import io.github.alokdebnath.parlo.feature.settings.SettingsScreen
import io.github.alokdebnath.parlo.flavor.FlavorFeatures
import io.github.alokdebnath.parlo.flavor.FlavorFeatures.flavorEntries
import kotlin.coroutines.cancellation.CancellationException

/** Where an intent asked the app to open. */
sealed interface StartDestination {
    data class Keypad(val number: String) : StartDestination
    data object Recents : StartDestination
    data object Contacts : StartDestination
    data class ViewContact(val contactId: Long) : StartDestination
    data class EditContact(val key: ContactEditKey) : StartDestination

    /** Record calls settings, from the "Voicemail is paused" notification (full build only). */
    data object RecorderSettings : StartDestination
}

/**
 * The app's screens. [showSetup] starts on the first-run setup instead; it is only read when the
 * app starts fresh, as a restored app comes back to the screens it had.
 */
@Composable
fun ParloApp(pendingDestination: StartDestination?, onDestinationConsumed: () -> Unit, showSetup: Boolean = false) {
    // Opened for a tab (a tel: link, the Contacts icon), the app starts on it rather than
    // showing Recents for a frame first.
    val startKey = remember {
        when {
            showSetup -> OnboardingKey
            pendingDestination is StartDestination.Keypad -> DialerKey(pendingDestination.number)
            pendingDestination == StartDestination.Contacts -> ContactsKey
            else -> RecentsKey
        }
    }
    val backStack = rememberNavBackStack(startKey)
    // A keypad another app opened (to dial a number) goes back to that app, not to Recents.
    var keypadFromOutside by rememberSaveable { mutableStateOf(pendingDestination is StartDestination.Keypad) }

    LaunchedEffect(pendingDestination) {
        // During the setup a tab asked for (by the Contacts icon, say) is let go: the setup ends on Recents.
        val tab = pendingDestination == StartDestination.Recents || pendingDestination == StartDestination.Contacts
        if (tab && backStack.lastOrNull() is OnboardingKey) {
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

            is StartDestination.ViewContact -> backStack.add(ContactDetailsKey(pendingDestination.contactId))

            is StartDestination.EditContact -> backStack.add(pendingDestination.key)

            StartDestination.RecorderSettings -> FlavorFeatures.recorderSettingsKey?.let(backStack::add)

            null -> return@LaunchedEffect
        }
        onDestinationConsumed()
    }

    val openSettings: () -> Unit = { backStack.add(SettingsKey) }
    val goBack: () -> Unit = { if (backStack.size > 1) backStack.removeLastOrNull() }
    // Recents is home: Back from the Keypad or Contacts tab goes there before leaving the app.
    val top = backStack.lastOrNull()
    // Only a switch to another tab ends "opened by another app"; a page pushed over the keypad
    // (settings, a contact) keeps it, so Back still returns to that app.
    LaunchedEffect(top) { if (top is RecentsKey || top is ContactsKey) keypadFromOutside = false }
    // Back on the setup's first page leaves the app, and the setup shows again next time.
    BackHandler(
        enabled = backStack.size == 1 && top !is RecentsKey && top !is OnboardingKey && !keypadFromOutside,
    ) {
        backStack.showTopLevel(RecentsKey)
    }
    val settingsNavigator = remember(backStack) {
        object : SettingsNavigator {
            override fun open(page: SettingsPage) {
                backStack.add(SettingsPageKey(page))
            }

            override val recordingAvailable = FlavorFeatures.RECORDING

            override fun openRecordingSettings() {
                FlavorFeatures.recorderSettingsKey?.let(backStack::add)
            }

            override fun previewCallDesign() {
                backStack.add(CallDesignPreviewKey)
            }

            override fun openVoicemail() {
                FlavorFeatures.voicemailKey?.let(backStack::add)
            }

            override fun back() = goBack()
        }
    }
    val contactsNavigator = remember(backStack) {
        object : ContactsNavigator {
            override fun openContact(contactId: Long) {
                backStack.add(ContactDetailsKey(contactId))
            }

            override fun editContact(key: ContactEditKey) {
                backStack.add(key)
            }

            override fun openGroups() {
                backStack.add(ContactGroupsKey)
            }

            override fun openGroup(groupId: Long, title: String) {
                backStack.add(ContactGroupKey(groupId, title))
            }

            override fun openTrash() {
                backStack.add(ContactTrashKey)
            }

            override fun openManage() {
                backStack.add(ManageContactsKey)
            }

            override fun openDuplicates() {
                backStack.add(ContactDuplicatesKey)
            }

            override fun openSettings() = openSettings()

            override fun back() = goBack()
        }
    }

    // A Surface, not a plain background, so text that sets no colour follows the theme
    // (onBackground) instead of defaulting to black.
    val tabBar = remember { TabBarState() }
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
                                entry<DialerKey>(metadata = ScreenTransitions.tab) { key ->
                                    DialerScreen(
                                        initialNumber = key.initialNumber,
                                        onOpenSettings = openSettings,
                                        onOpenSpeedDial = { backStack.add(SpeedDialKey) },
                                        onAddContact = { number ->
                                            contactsNavigator.editContact(ContactEditKey(phone = number))
                                        },
                                        onOpenContact = contactsNavigator::openContact,
                                        onOpenSearch = { backStack.add(SearchKey) },
                                    )
                                }
                                entry<SearchKey> {
                                    SearchScreen(onBack = goBack, onOpenContact = contactsNavigator::openContact)
                                }
                                entry<SpeedDialKey> { SpeedDialScreen(onBack = goBack) }
                                entry<RecentsKey>(metadata = ScreenTransitions.tab) {
                                    RecentsScreen(
                                        onOpenDetails = { number ->
                                            backStack.add(CallDetailsKey(number))
                                            Unit
                                        },
                                        onOpenSettings = openSettings,
                                        onOpenKeypad = { backStack.showTopLevel(DialerKey()) },
                                        onOpenRecordingSettings = {
                                            FlavorFeatures.recorderSettingsKey?.let(backStack::add)
                                        },
                                        onOpenRecordings = if (FlavorFeatures.RECORDING) {
                                            { backStack.add(RecordingsKey) }
                                        } else {
                                            null
                                        },
                                    )
                                }
                                entry<CallDetailsKey> { key ->
                                    CallDetailsScreen(
                                        number = key.number,
                                        onBack = goBack,
                                        onOpenContact = contactsNavigator::openContact,
                                        onAddContact = { number ->
                                            contactsNavigator.editContact(ContactEditKey(phone = number))
                                        },
                                    )
                                }
                                entry<ContactsKey>(metadata = ScreenTransitions.tab) {
                                    ContactsScreen(navigator = contactsNavigator)
                                }
                                entry<ContactDetailsKey> { key ->
                                    ContactDetailsScreen(contactId = key.contactId, navigator = contactsNavigator)
                                }
                                entry<ContactEditKey> { key ->
                                    ContactEditScreen(
                                        key = key,
                                        navigator = contactsNavigator,
                                        onSaved = { id ->
                                            backStack.removeLastOrNull()
                                            if (key.contactId == null) backStack.add(ContactDetailsKey(id))
                                        },
                                    )
                                }
                                entry<ContactGroupsKey> { ContactGroupsScreen(navigator = contactsNavigator) }
                                entry<ContactGroupKey> { key ->
                                    ContactGroupScreen(key.groupId, key.title, contactsNavigator)
                                }
                                entry<ContactTrashKey> { ContactTrashScreen(navigator = contactsNavigator) }
                                entry<ManageContactsKey> { ManageContactsScreen(navigator = contactsNavigator) }
                                entry<ContactDuplicatesKey> {
                                    ContactDuplicatesScreen(navigator = contactsNavigator)
                                }
                                entry<RecordingsKey> { RecordingsScreen(onBack = goBack) }
                                entry<OnboardingKey> {
                                    OnboardingScreen(
                                        offerRecording = FlavorFeatures.RECORDING,
                                        onFinished = { setUpRecording ->
                                            backStack.showTopLevel(RecentsKey)
                                            if (setUpRecording) FlavorFeatures.recorderSettingsKey?.let(backStack::add)
                                        },
                                    )
                                }
                                entry<CallDesignPreviewKey> { CallDesignPreviewScreen(onBack = goBack) }
                                entry<SettingsKey> { SettingsScreen(navigator = settingsNavigator) }
                                entry<SettingsPageKey> { key ->
                                    SettingsPageScreen(page = key.page, navigator = settingsNavigator)
                                }
                                flavorEntries(onBack = goBack, onOpenRecordings = {
                                    backStack.add(RecordingsKey)
                                }, navigate = { backStack.add(it) })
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

                val current = TopLevelDestination.of(backStack.lastOrNull())
                // The last tab stays drawn while the bar slides away to a pushed screen.
                var lastTab by remember { mutableStateOf(current ?: TopLevelDestination.entries.first()) }
                if (current != null) lastTab = current
                val showTabs = current != null && tabBar.visible
                // The bar belongs to the tab screen: when a screen opens over it, or a button
                // goes back to it, it moves with that screen. It only slides down and up on its
                // own when a tab screen hides it, as for search.
                val barWithPage = rememberBarWithPage(onTab = current != null, visible = tabBar.visible)
                val barEnter = if (barWithPage) {
                    ScreenTransitions.returnWithPage(pageShift)
                } else {
                    slideInVertically(ParloMotion.standard()) { it } + fadeIn(ParloMotion.standard())
                }
                val barExit = if (barWithPage) {
                    ScreenTransitions.leaveWithPage(pageShift)
                } else {
                    slideOutVertically(ParloMotion.standard()) { it } + fadeOut(ParloMotion.standard())
                }
                // A soft fade behind the floating bar, so the list dissolves under it instead of
                // running into it.
                AnimatedVisibility(
                    visible = showTabs,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = if (barWithPage) barEnter else fadeIn(ParloMotion.standard()),
                    exit = if (barWithPage) barExit else fadeOut(ParloMotion.standard()),
                ) {
                    val page = MaterialTheme.colorScheme.background
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(
                                BOTTOM_FADE + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                            )
                            .background(
                                Brush.verticalGradient(
                                    0f to page.copy(alpha = 0f),
                                    0.4f to page.copy(alpha = 0.92f),
                                    1f to page,
                                ),
                            ),
                    )
                }
                AnimatedVisibility(
                    visible = showTabs,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = barEnter,
                    exit = barExit,
                ) {
                    BottomTabs(current = lastTab, onSelect = { backStack.showTopLevel(it.key) })
                }
                // Messages float above the tab bar or a screen's action bar when one shows, above
                // the navigation bar otherwise.
                val lift by animateDpAsState(
                    if (showTabs || tabBar.actionBarShowing) TAB_BAR_CLEARANCE else 16.dp,
                    ParloMotion.gentle(),
                    label = "lift",
                )
                MessageHost(
                    messages,
                    Modifier
                        .align(Alignment.BottomCenter)
                        // Above the keyboard when it is up, so a message never hides behind it.
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                        .padding(bottom = lift),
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
    val tabs = TopLevelDestination.entries
    val labels = tabs.map { stringResource(it.label) }
    val items = remember(labels) { tabs.mapIndexed { i, tab -> TabItem(tab.icon, tab.selectedIcon, labels[i]) } }
    FloatingTabBar(
        items = items,
        selected = tabs.indexOf(current),
        onSelect = { onSelect(tabs[it]) },
        modifier = modifier,
    )
}

/** Tabs replace the whole stack; Back from a tab other than Recents goes to Recents first. */
private fun NavBackStack<NavKey>.showTopLevel(key: NavKey) {
    if (size == 1 && lastOrNull() == key) return
    clear()
    add(key)
}

private val BOTTOM_FADE = 88.dp

/** Room for the floating tab bar under a message. */
private val TAB_BAR_CLEARANCE = 84.dp

/**
 * Whether the tab bar's last show or hide came from moving between a tab screen and a screen
 * opened over it (it then moves with the page) or from the tab screen itself hiding it. Plain
 * fields, not state: the answer must hold for the whole animation, not flip on the next frame.
 */
private class BarMotion(var onTab: Boolean, var visible: Boolean) {
    var withPage = false
}

/**
 * Whether the bar moves with the page, decided from what changed since the last applied composition. It is
 * worked out without writing anything during composition; the result is stored afterwards, so it holds for the
 * whole animation instead of flipping on the next frame.
 */
@Composable
private fun rememberBarWithPage(onTab: Boolean, visible: Boolean): Boolean {
    val last = remember { BarMotion(onTab, visible) }
    val withPage = when {
        onTab != last.onTab -> true
        visible != last.visible -> false
        else -> last.withPage
    }
    SideEffect {
        last.onTab = onTab
        last.visible = visible
        last.withPage = withPage
    }
    return withPage
}
