package io.github.alokdebnath.parlo.telecom

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

internal fun Context.isScreenOn(): Boolean = getSystemService<PowerManager>()?.isInteractive == true

/**
 * Whether the screen is on and the phone is unlocked. [unlocked] is the latest of [unlocks]: right
 * after an unlock the keyguard may still report itself as locked for a moment.
 */
internal fun Context.isPhoneInUse(unlocked: Boolean = false): Boolean =
    isScreenOn() && (unlocked || getSystemService<KeyguardManager>()?.isKeyguardLocked == false)

/** True each time the phone is unlocked, false at the start and each time its screen turns on or off. */
internal fun Context.unlocks(): Flow<Boolean> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(intent.action == Intent.ACTION_USER_PRESENT)
        }
    }
    val filter = IntentFilter().apply {
        addAction(Intent.ACTION_SCREEN_ON)
        addAction(Intent.ACTION_SCREEN_OFF)
        addAction(Intent.ACTION_USER_PRESENT)
    }
    // Exported because System UI, an app of its own, sends the unlock. Only the system may send any of these.
    ContextCompat.registerReceiver(this@unlocks, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
    trySend(false)
    awaitClose { unregisterReceiver(receiver) }
}.conflate()
