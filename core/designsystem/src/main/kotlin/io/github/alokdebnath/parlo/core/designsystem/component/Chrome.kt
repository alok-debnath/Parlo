package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Whether the app's floating tab bar shows. Screens hide it while they show their own bottom
 * bar (selection actions, a keyboard-heavy page), as One UI swaps the tabs for an action bar.
 */
@Stable
class TabBarState {
    private var hiders by mutableIntStateOf(0)

    /** False while any screen asks for the tab bar to be hidden. */
    val visible: Boolean get() = hiders == 0

    internal fun hide() {
        hiders++
    }

    internal fun show() {
        hiders = (hiders - 1).coerceAtLeast(0)
    }

    private var actionBars by mutableIntStateOf(0)

    /** True while a screen shows a [BottomActionBar], so messages float above it too. */
    val actionBarShowing: Boolean get() = actionBars > 0

    internal fun actionBarShown() {
        actionBars++
    }

    internal fun actionBarHidden() {
        actionBars = (actionBars - 1).coerceAtLeast(0)
    }
}

val LocalTabBarState = staticCompositionLocalOf { TabBarState() }

/** Counts a [BottomActionBar] as on screen while [showing], so messages are lifted above it. */
@Composable
internal fun ReportActionBar(showing: Boolean) {
    val state = LocalTabBarState.current
    DisposableEffect(state, showing) {
        if (showing) state.actionBarShown()
        onDispose { if (showing) state.actionBarHidden() }
    }
}

/** Hides the tab bar for as long as this is in the composition with [hidden] true. */
@Composable
fun HideTabBar(hidden: Boolean = true) {
    val state = LocalTabBarState.current
    DisposableEffect(state, hidden) {
        if (hidden) state.hide()
        onDispose { if (hidden) state.show() }
    }
}
