package io.github.alokdebnath.parlo.core.designsystem.component

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Asks for the phone's own screen lock (PIN, pattern, password, fingerprint or face, whatever the
 * user set up) before something that can't be undone. On a phone with no screen lock there is
 * nothing to ask, so the action goes ahead; the caller's own confirmation is the safeguard then.
 */
class DeviceAuth internal constructor(private val context: Context) {
    /** Runs [onConfirmed] once the user proves it's them; does nothing if they cancel or fail. */
    fun confirm(title: String, onConfirmed: () -> Unit) {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (keyguard == null || !keyguard.isDeviceSecure) {
            onConfirmed()
            return
        }
        val prompt = BiometricPrompt.Builder(context)
            .setTitle(title)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
                } else {
                    @Suppress("DEPRECATION")
                    setDeviceCredentialAllowed(true)
                }
            }
            .build()
        // A prompt that can't be shown keeps the action from running; it never crashes the screen.
        runCatching {
            prompt.authenticate(
                CancellationSignal(),
                context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onConfirmed()
                },
            )
        }.onFailure { Log.w("DeviceAuth", "Could not ask for the screen lock", it) }
    }
}

@Composable
fun rememberDeviceAuth(): DeviceAuth {
    val context = LocalContext.current
    return remember(context) { DeviceAuth(context) }
}
