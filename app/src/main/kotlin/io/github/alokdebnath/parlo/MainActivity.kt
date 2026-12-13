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
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.designsystem.component.KeyboardDismissOnTapOutside
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloTheme
import io.github.alokdebnath.parlo.core.model.AppearanceSettings
import io.github.alokdebnath.parlo.feature.contacts.ContactEditKey
import io.github.alokdebnath.parlo.navigation.ParloApp
import io.github.alokdebnath.parlo.navigation.StartDestination
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
                KeyboardDismissOnTapOutside(Modifier.fillMaxSize()) {
                    ParloApp(
                        pendingDestination = pendingDestination.value,
                        onDestinationConsumed = { pendingDestination.value = null },
                    )
                }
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
        val data = intent.data
        val isContactUri = data?.authority == ContactsContract.AUTHORITY
        when {
            intent.component?.className?.substringAfterLast('.')?.startsWith(CONTACTS_ALIAS_PREFIX) == true ->
                pendingDestination.value =
                    StartDestination.Contacts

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
        /** Class-name prefix of the Contacts launcher aliases (`ContactsCradle`, ...), which open on Contacts. */
        private const val CONTACTS_ALIAS_PREFIX = "Contacts"

        const val ACTION_SHOW_RECENTS = "io.github.alokdebnath.parlo.action.SHOW_RECENTS"

        /** Sent by core:recorder's voicemail status notice; kept in step with its constant. */
        const val ACTION_SHOW_RECORDER_SETTINGS = "io.github.alokdebnath.parlo.action.SHOW_RECORDER_SETTINGS"
    }
}
