package io.github.alokdebnath.parlo

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.appicon.AppIconSwitcher
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.designsystem.component.KeyboardDismissOnTapOutside
import io.github.alokdebnath.parlo.core.designsystem.component.ProvideBlurEffects
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloTheme
import io.github.alokdebnath.parlo.core.model.AppearanceSettings
import io.github.alokdebnath.parlo.core.telecom.DialerRole
import io.github.alokdebnath.parlo.feature.contacts.ContactEditKey
import io.github.alokdebnath.parlo.feature.onboarding.needsSetup
import io.github.alokdebnath.parlo.navigation.ParloApp
import io.github.alokdebnath.parlo.navigation.StartDestination
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settingsRepository: SettingsRepository

    @Inject lateinit var appIconSwitcher: AppIconSwitcher

    /** Whether to start on the first-run setup; null until the saved settings say. */
    private val showSetup = mutableStateOf<Boolean?>(null)

    /** Where an incoming intent asked the app to go, waiting to be applied by the UI. */
    private val pendingDestination = mutableStateOf<StartDestination?>(null)

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        if (savedInstanceState?.getBoolean(KEY_SETUP_DECIDED) == true) {
            // A restored app returns to the screens it had, the setup among them if it was open.
            showSetup.value = false
        } else {
            lifecycleScope.launch { decideSetup() }
        }
        // After an update that changed the default launcher names, or an interrupted icon switch.
        lifecycleScope.launch { appIconSwitcher.repair() }
        setContent {
            val appearance by settingsRepository.appearance.collectAsState(AppearanceSettings())
            ParloTheme(style = appearance.themeStyle, darkMode = appearance.darkMode) {
                ProvideBlurEffects(userEnabled = appearance.blurEffects) {
                    KeyboardDismissOnTapOutside(Modifier.fillMaxSize()) {
                        // The settings take a moment to read on a cold start; until then only the
                        // window's background shows, never a screen that the setup then replaces.
                        showSetup.value?.let { setup ->
                            ParloApp(
                                pendingDestination = pendingDestination.value,
                                onDestinationConsumed = { pendingDestination.value = null },
                                showSetup = setup,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Turned before the settings were read, the app decides again rather than skip the setup.
        outState.putBoolean(KEY_SETUP_DECIDED, showSetup.value != null)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /**
     * The first-run setup shows once, on a plain launch (or from the Contacts icon); opened to dial
     * or show a contact, the app does that and the setup waits for the next launch. Someone
     * updating a Parlo that is already their phone app never sees it; nor does someone whose setup
     * was cut short after Parlo became the phone app, as the rest of it is optional.
     */
    private suspend fun decideSetup() {
        val done = settingsRepository.setupDone.first()
        val needed = needsSetup(done, DialerRole.isHeld(this))
        if (!done && !needed) settingsRepository.markSetupDone()
        val destination = pendingDestination.value
        val plainLaunch = destination == null || destination == StartDestination.Contacts ||
            destination == StartDestination.Recents
        val setup = needed && plainLaunch
        showSetup.value = setup
        // The setup asks for notifications along with the rest.
        if (!setup) askForNotifications()
    }

    /** Incoming calls appear as notifications, so Parlo needs this permission on Android 13+. */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun handleIntent(intent: Intent) {
        val data = intent.data
        val isContactUri = data?.authority == ContactsContract.AUTHORITY
        when {
            intent.action == ACTION_SHOW_CONTACTS -> pendingDestination.value = StartDestination.Contacts

            intent.action == ACTION_SHOW_RECENTS -> pendingDestination.value = StartDestination.Recents

            intent.action == ACTION_SHOW_RECORDER_SETTINGS ->
                pendingDestination.value = StartDestination.RecorderSettings

            intent.action == Intent.ACTION_INSERT ->
                pendingDestination.value =
                    StartDestination.EditContact(intent.insertExtras())

            intent.action == Intent.ACTION_INSERT_OR_EDIT ->
                pendingDestination.value =
                    StartDestination.EditContact(intent.insertExtras())

            isContactUri && (intent.action == Intent.ACTION_VIEW || intent.action == Intent.ACTION_EDIT) -> {
                val edit = intent.action == Intent.ACTION_EDIT
                lifecycleScope.launch {
                    val id = withContext(Dispatchers.IO) { contactIdOf(data!!) } ?: return@launch
                    pendingDestination.value = if (edit) {
                        StartDestination.EditContact(ContactEditKey(contactId = id))
                    } else {
                        StartDestination.ViewContact(id)
                    }
                }
            }

            intent.action == Intent.ACTION_DIAL || intent.action == Intent.ACTION_VIEW ->
                pendingDestination.value = StartDestination.Keypad(data?.schemeSpecificPart.orEmpty())
        }
    }

    private fun Intent.insertExtras() = ContactEditKey(
        phone = getStringExtra(ContactsContract.Intents.Insert.PHONE),
        name = getStringExtra(ContactsContract.Intents.Insert.NAME),
        email = getStringExtra(ContactsContract.Intents.Insert.EMAIL),
    )

    /** The contact id behind a contacts URI: a contact, lookup or raw contact URI. */
    private fun contactIdOf(uri: Uri): Long? = runCatching {
        val lookup = if (uri.pathSegments.firstOrNull() == "raw_contacts") {
            ContactsContract.RawContacts.getContactLookupUri(contentResolver, uri)
        } else {
            uri
        }
        lookup?.let { ContactsContract.Contacts.lookupContact(contentResolver, it) }?.let(ContentUris::parseId)
    }.getOrNull()

    companion object {
        /** Sent by [LauncherActivity] for the Contacts launcher icons, which open on Contacts. */
        const val ACTION_SHOW_CONTACTS = "io.github.alokdebnath.parlo.action.SHOW_CONTACTS"

        private const val KEY_SETUP_DECIDED = "setup_decided"

        const val ACTION_SHOW_RECENTS = "io.github.alokdebnath.parlo.action.SHOW_RECENTS"

        /** Sent by core:recorder's voicemail status notice; kept in step with its constant. */
        const val ACTION_SHOW_RECORDER_SETTINGS = "io.github.alokdebnath.parlo.action.SHOW_RECORDER_SETTINGS"
    }
}
