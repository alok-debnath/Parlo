package io.github.alokdebnath.parlo.core.designsystem.component

import android.os.Build
import android.view.WindowManager
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import java.util.function.Consumer

/**
 * Whether frosted surfaces (menus, the tab bar, call buttons) blur what is behind them. Off when
 * the user turned Blur effects off, or while Android turns window blur off, as it does in battery
 * saver. Surfaces then use their solid or translucent look. Set it with [ProvideBlurEffects].
 */
val LocalBlurEnabled = staticCompositionLocalOf { true }

/** Provides [LocalBlurEnabled]: on when [userEnabled] and Android currently allows blur. */
@Composable
fun ProvideBlurEffects(userEnabled: Boolean, content: @Composable () -> Unit) {
    val allowed = rememberSystemBlurAllowed()
    CompositionLocalProvider(LocalBlurEnabled provides (userEnabled && allowed), content = content)
}

/**
 * Whether Android allows blur right now. From Android 12 this follows cross-window blur, which
 * Android turns off in battery saver, when the GPU can't afford it, and for some video. Before
 * Android 12 there is no blur to turn off, so it is true and surfaces use their fallbacks anyway.
 */
@Composable
fun rememberSystemBlurAllowed(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rememberCrossWindowBlurEnabled() else true

/** True when this phone can blur at all (Android 12+, which added RenderEffect). */
@get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
val DeviceCanBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * How frosted surfaces are right now, from 0 (blur off) to 1, easing between the two when
 * [LocalBlurEnabled] changes so a surface crossfades between its looks instead of jumping.
 */
@Composable
fun animateFrost(): Float {
    val frost by animateFloatAsState(
        if (LocalBlurEnabled.current) 1f else 0f,
        ParloMotion.gentle(),
        label = "frost",
    )
    return frost
}

@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun rememberCrossWindowBlurEnabled(): Boolean {
    val context = LocalContext.current
    val windowManager = remember(context) { context.getSystemService(WindowManager::class.java) }
    var enabled by remember(windowManager) { mutableStateOf(windowManager.isCrossWindowBlurEnabled) }
    DisposableEffect(windowManager) {
        // Called at once with the current value, then on every change.
        val listener = Consumer<Boolean> { enabled = it }
        windowManager.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
        onDispose { windowManager.removeCrossWindowBlurEnabledListener(listener) }
    }
    return enabled
}
