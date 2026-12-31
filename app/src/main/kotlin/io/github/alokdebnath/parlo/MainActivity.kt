package io.github.alokdebnath.parlo

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.alokdebnath.parlo.core.data.appicon.AppIconSwitcher
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.data.util.PermissionsChanged
import io.github.alokdebnath.parlo.core.designsystem.component.KeyboardDismissOnTapOutside
import io.github.alokdebnath.parlo.core.designsystem.component.LocalContentReady
import io.github.alokdebnath.parlo.core.designsystem.component.ProvideBlurEffects
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloTheme
import io.github.alokdebnath.parlo.core.messaging.MessageAddresses
import io.github.alokdebnath.parlo.core.messaging.MessageScheduler
import io.github.alokdebnath.parlo.core.messaging.MessagesRepository
import io.github.alokdebnath.parlo.core.messaging.MessagingLaunch
import io.github.alokdebnath.parlo.core.messaging.SmsRole
import io.github.alokdebnath.parlo.core.model.AppearanceSettings
import io.github.alokdebnath.parlo.core.telecom.DialerRole
import io.github.alokdebnath.parlo.feature.contacts.ContactEditKey
import io.github.alokdebnath.parlo.feature.onboarding.needsSetup
import io.github.alokdebnath.parlo.navigation.ParloApp
import io.github.alokdebnath.parlo.navigation.StartDestination
import io.github.alokdebnath.parlo.navigation.isTab
import io.github.alokdebnath.parlo.navigation.toStartDestination
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@AndroidEntryPoint
open class MainActivity : ComponentActivity() {
    @Inject lateinit var settingsRepository: SettingsRepository

    @Inject lateinit var appIconSwitcher: AppIconSwitcher

    @Inject lateinit var permissionsChanged: PermissionsChanged

    @Inject lateinit var messages: MessagesRepository

    @Inject lateinit var scheduler: MessageScheduler

    /** Whether this window is the separate Messages app ([MessagesActivity]) rather than the phone app. */
    protected open val messagesOnly = false

    /** The permissions the shared readers depend on, as last seen; a change restarts them. */
    private var seenReadPermissions: List<Boolean>? = null

    /** Whether to start on the first-run setup; null until the saved settings say. */
    private val showSetup = mutableStateOf<Boolean?>(null)

    /** The saved look; null until read, so the first frame is never drawn in the wrong theme. */
    private val appearance = mutableStateOf<AppearanceSettings?>(null)

    /** Whether the screen the app opens on has reported its content ([LocalContentReady]). */
    private var contentReady = false

    /** Whether the first frame may be drawn: the content is in, or it took too long. */
    private var firstFrameAllowed = false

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
        lifecycleScope.launch {
            settingsRepository.appearance.collect {
                appearance.value = it
                // Messages went back to being a tab: this window is no longer an app.
                if (messagesOnly && !it.separateMessages) finishAndRemoveTask()
            }
        }
        // Only a fresh launch onto a tab waits for its content: those are the screens that report
        // it. A restored app, or one opened onto another screen, draws as soon as it can.
        val destination = pendingDestination.value
        if (destination == StartDestination.Messages) {
            // Start the shared provider read alongside setup and theme loading.
            lifecycleScope.launch(Dispatchers.Default) { messages.observeConversations().first() }
        }
        val opensOnTab = destination.isTab() || destination is StartDestination.Keypad
        if (savedInstanceState == null && opensOnTab) {
            holdFirstFrame()
        }
        setContent {
            val look = appearance.value ?: return@setContent
            ParloTheme(style = look.themeStyle, darkMode = look.darkMode) {
                ProvideBlurEffects(userEnabled = look.blurEffects) {
                    KeyboardDismissOnTapOutside(Modifier.fillMaxSize()) {
                        // The settings take a moment to read on a cold start; until then only the
                        // window's background shows, never a screen that the setup then replaces.
                        showSetup.value?.let { setup ->
                            CompositionLocalProvider(LocalContentReady provides markContentReady) {
                                ParloApp(
                                    pendingDestination = pendingDestination.value,
                                    onDestinationConsumed = { pendingDestination.value = null },
                                    showSetup = setup,
                                    separateMessages = look.separateMessages,
                                    messagesOnly = messagesOnly,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private val markContentReady: () -> Unit = { contentReady = true }

    /**
     * Keeps the window from drawing until the screen the app opens on has its content, so the app
     * opens on a finished screen (the launch animation and splash cover the wait) rather than on a
     * blank window that then fills in. Never longer than [FIRST_FRAME_LIMIT_MILLIS]. Android
     * retries the draw every frame while it is held.
     */
    private fun holdFirstFrame() {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (!contentReady && !firstFrameAllowed) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            },
        )
        lifecycleScope.launch {
            delay(FIRST_FRAME_LIMIT_MILLIS)
            firstFrameAllowed = true
        }
    }

    override fun onResume() {
        super.onResume()
        // Any permission dialog or the Settings screen pauses the activity, so this catches every grant.
        val now = READ_PERMISSIONS.map {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
        if (seenReadPermissions != null && seenReadPermissions != now) permissionsChanged.invalidate()
        seenReadPermissions = now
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
        // The setup is the phone app's; Messages on its own is only there once that was set up.
        val setup = needed && destination.isTab() && !messagesOnly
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
        // Shortcuts pinned by an older version open this activity by name. Messages may since have moved out.
        if (!messagesOnly && intent.action == MessagingLaunch.ACTION_SHOW_CONVERSATION &&
            settingsRepository.snapshot.value?.appearance?.separateMessages == true
        ) {
            startActivity(Intent(intent).setClass(this, MessagesActivity::class.java))
            return
        }
        val uri = intent.data
        val edit = intent.action == Intent.ACTION_EDIT
        if (uri?.authority == ContactsContract.AUTHORITY && (edit || intent.action == Intent.ACTION_VIEW)) {
            lifecycleScope.launch {
                val id = withContext(Dispatchers.IO) { contactIdOf(uri) } ?: return@launch
                pendingDestination.value = if (edit) {
                    StartDestination.EditContact(ContactEditKey(contactId = id))
                } else {
                    StartDestination.ViewContact(id)
                }
            }
        } else if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE) {
            // Shared from another app: a new message with the text and files, once someone is chosen. The
            // files are copied at once: the sharing app's permission to read them may not last that long.
            val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            val shared = sharedFiles(intent)
            lifecycleScope.launch {
                val kept = withContext(Dispatchers.IO) { shared.mapNotNull { scheduler.keepCopy(it) } }
                pendingDestination.value = StartDestination.NewMessage(draft = text, attachments = kept)
            }
        } else if (uri?.scheme?.lowercase() in MESSAGE_SCHEMES) {
            // An sms: link from another app: its conversation is looked up (or started) first.
            val addresses = MessageAddresses.fromUri(uri!!)
            val draft =
                MessageAddresses.bodyOf(uri) ?: intent.getStringExtra("sms_body")
                    ?: intent.getStringExtra(Intent.EXTRA_TEXT)
            lifecycleScope.launch {
                // Until Parlo is the messaging app it can't start conversations: the tab shows how to switch.
                val threadId = if (addresses.isEmpty() || !SmsRole.isHeld(this@MainActivity)) {
                    null
                } else {
                    runCatching { messages.threadIdFor(addresses) }.getOrNull()
                }
                pendingDestination.value = when {
                    !SmsRole.isHeld(this@MainActivity) -> StartDestination.Messages
                    threadId != null -> StartDestination.Conversation(threadId, draft)
                    else -> StartDestination.NewMessage(draft)
                }
            }
        } else {
            intent.toStartDestination()?.let { pendingDestination.value = it }
        }
    }

    /** The files an ACTION_SEND or ACTION_SEND_MULTIPLE intent carries. */
    private fun sharedFiles(intent: Intent): List<Uri> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            ?: listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
    } else {
        @Suppress("DEPRECATION")
        intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            ?: listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
    }.orEmpty()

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
        /** The longest the first frame waits for the start screen's content. */
        private const val FIRST_FRAME_LIMIT_MILLIS = 1_000L

        private val READ_PERMISSIONS = listOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.READ_SMS,
        )

        private val MESSAGE_SCHEMES = setOf("sms", "smsto", "mms", "mmsto")

        /** Sent by [LauncherActivity] for the Contacts launcher icons, which open on Contacts. */
        const val ACTION_SHOW_CONTACTS = "io.github.alokdebnath.parlo.action.SHOW_CONTACTS"

        private const val KEY_SETUP_DECIDED = "setup_decided"
    }
}
