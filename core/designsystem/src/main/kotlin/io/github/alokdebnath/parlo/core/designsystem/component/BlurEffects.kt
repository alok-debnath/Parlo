package io.github.alokdebnath.parlo.core.designsystem.component

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.ChecksSdkIntAtLeast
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
import androidx.core.content.ContextCompat
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion

/**
 * Whether frosted surfaces (menus, the tab bar, call buttons) blur what is behind them. Off when
 * the user turned Blur effects off, in battery saver, or with "Disable window blurs" on. Surfaces
 * then use their solid or translucent look. Set it with [ProvideBlurEffects].
 */
val LocalBlurEnabled = staticCompositionLocalOf { true }

/** Whether Android currently allows blur, whatever the user chose; set by [ProvideBlurEffects]. */
val LocalSystemBlurAllowed = staticCompositionLocalOf { true }

/** Provides [LocalBlurEnabled]: on when [userEnabled] and Android currently allows blur. */
@Composable
fun ProvideBlurEffects(userEnabled: Boolean, content: @Composable () -> Unit) {
    val allowed = rememberSystemBlurAllowed()
    CompositionLocalProvider(
        LocalSystemBlurAllowed provides allowed,
        LocalBlurEnabled provides (userEnabled && allowed),
        content = content,
    )
}

/**
 * Whether Android allows blur right now: not in battery saver, and not with the developer option
 * "Disable window blurs" on. Parlo blurs inside its own window (RenderEffect), so it doesn't
 * follow cross-window blur: some phone makers (Motorola, for one) turn that off for the whole
 * system although in-app blur runs fine. Before Android 12 there is no blur to turn off, so it is
 * true and surfaces use their fallbacks anyway.
 */
@Composable
private fun rememberSystemBlurAllowed(): Boolean {
    val context = LocalContext.current
    val powerManager = remember(context) { context.getSystemService(PowerManager::class.java) }
    fun read() = powerManager?.isPowerSaveMode != true && !windowBlursDisabled(context)
    var allowed by remember(context) { mutableStateOf(read()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                allowed = read()
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                allowed = read()
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(DISABLE_WINDOW_BLURS),
            false,
            observer,
        )
        allowed = read()
        onDispose {
            context.unregisterReceiver(receiver)
            context.contentResolver.unregisterContentObserver(observer)
        }
    }
    return allowed
}

/** The developer option "Disable window blurs" (Settings.Global.DISABLE_WINDOW_BLURS, hidden API). */
private const val DISABLE_WINDOW_BLURS = "disable_window_blurs"

private fun windowBlursDisabled(context: Context): Boolean =
    Settings.Global.getInt(context.contentResolver, DISABLE_WINDOW_BLURS, 0) != 0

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
