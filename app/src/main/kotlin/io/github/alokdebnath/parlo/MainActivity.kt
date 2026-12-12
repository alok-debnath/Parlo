package io.github.alokdebnath.parlo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloTheme
import io.github.alokdebnath.parlo.core.model.AppearanceSettings
import io.github.alokdebnath.parlo.navigation.ParloApp
import io.github.alokdebnath.parlo.navigation.StartDestination
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settingsRepository: SettingsRepository

    /** Where an incoming intent asked the app to go, waiting to be applied by the UI. */
    private val pendingDestination = mutableStateOf<StartDestination?>(null)

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIntent(intent)
            askForNotifications()
        }
        setContent {
            val appearance by settingsRepository.appearance.collectAsState(AppearanceSettings())
            ParloTheme(style = appearance.themeStyle, darkMode = appearance.darkMode) {
                ParloApp(
                    pendingDestination = pendingDestination.value,
                    onDestinationConsumed = { pendingDestination.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Incoming calls appear as notifications, so Parlo needs this permission on Android 13+. */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun handleIntent(intent: Intent) {
        pendingDestination.value = when (intent.action) {
            Intent.ACTION_DIAL, Intent.ACTION_VIEW -> StartDestination.Keypad(intent.data?.schemeSpecificPart.orEmpty())
            ACTION_SHOW_RECENTS -> StartDestination.Recents
            else -> null
        }
    }

    companion object {
        const val ACTION_SHOW_RECENTS = "io.github.alokdebnath.parlo.action.SHOW_RECENTS"
    }
}
