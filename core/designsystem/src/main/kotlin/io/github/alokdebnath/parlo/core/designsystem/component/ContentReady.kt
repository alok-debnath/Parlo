package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Told when the screen the app opens on has its content to show. The app holds its first frame
 * until then (with a time limit), so it opens on a finished screen instead of placeholders that
 * fill in. Screens report it with [ReportContentReady]; elsewhere it does nothing.
 */
val LocalContentReady = staticCompositionLocalOf<() -> Unit> { {} }

/** Reports [LocalContentReady] once [ready] is true. */
@Composable
fun ReportContentReady(ready: Boolean) {
    val report = LocalContentReady.current
    LaunchedEffect(ready, report) {
        if (ready) report()
    }
}
