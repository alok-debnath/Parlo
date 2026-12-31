package io.github.alokdebnath.parlo.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.R
import io.github.alokdebnath.parlo.core.designsystem.component.FloatingTabBar
import io.github.alokdebnath.parlo.core.designsystem.component.LocalTabBarState
import io.github.alokdebnath.parlo.core.designsystem.component.MessageHost
import io.github.alokdebnath.parlo.core.designsystem.component.MessageHostState
import io.github.alokdebnath.parlo.core.designsystem.component.TabItem
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion

private val BOTTOM_FADE = 88.dp

/** Room for the floating tab bar under a message. */
private val TAB_BAR_CLEARANCE = 84.dp

/**
 * The floating tab bar with the fade behind it, and the messages that float above it (or above a
 * screen's action bar, or above the navigation bar when neither shows). With no [tabs] there is no bar.
 */
@Composable
internal fun BoxScope.TabBarOverlay(
    backStack: NavBackStack<NavKey>,
    tabs: List<TopLevelDestination>,
    messages: MessageHostState,
    pageShift: Int,
) {
    val tabBar = LocalTabBarState.current
    val current = TopLevelDestination.of(backStack.lastOrNull())?.takeIf { it in tabs }
    // The last tab stays drawn while the bar slides away to a pushed screen.
    var lastTab by remember { mutableStateOf(current ?: TopLevelDestination.entries.first()) }
    if (current != null) lastTab = current
    val showTabs = current != null && tabBar.visible
    // The bar belongs to the tab screen: when a screen opens over it, or a button goes back to it,
    // it moves with that screen. It only slides down and up on its own when a tab screen hides it,
    // as for search.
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
    // A soft fade behind the bar, so the list dissolves under it instead of running into it.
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
                .height(BOTTOM_FADE + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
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
        BottomTabs(tabs, current = lastTab, onSelect = { backStack.showTopLevel(it.key) })
    }
    // Read in the layout phase (offset), so the animation doesn't recompose the app every frame.
    val lift = animateDpAsState(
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
            .offset { IntOffset(0, -lift.value.roundToPx()) },
    )
}

@Composable
private fun BottomTabs(
    tabs: List<TopLevelDestination>,
    current: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
    badges: TabBadgesViewModel = hiltViewModel(),
) {
    val labels = tabs.map { stringResource(it.label) }
    val unread by badges.unreadConversations.collectAsStateWithLifecycle()
    val unreadLabel = pluralStringResource(R.plurals.nav_messages_unread, unread, unread)
    val items = remember(tabs, labels, unread, unreadLabel) {
        tabs.mapIndexed { i, tab ->
            val badge = if (tab == TopLevelDestination.Messages) unread else 0
            TabItem(tab.icon, tab.selectedIcon, labels[i], badge, unreadLabel.takeIf { badge > 0 })
        }
    }
    FloatingTabBar(
        items = items,
        selected = tabs.indexOf(current),
        onSelect = { onSelect(tabs[it]) },
        modifier = modifier,
    )
}

/**
 * Whether the tab bar's last show or hide came from moving between a tab screen and a screen
 * opened over it (it then moves with the page) or from the tab screen itself hiding it. Plain
 * fields, not state: the answer must hold for the whole animation, not flip on the next frame.
 */
private class BarMotion(var onTab: Boolean, var visible: Boolean) {
    var withPage = false
}

/**
 * Whether the bar moves with the page, decided from what changed since the last applied
 * composition. Nothing is written during composition; the result is stored afterwards.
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
