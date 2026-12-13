package io.github.alokdebnath.parlo.feature.settings

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.appicon.AppIcon
import io.github.alokdebnath.parlo.core.data.appicon.AppIconSwitcher
import io.github.alokdebnath.parlo.core.data.blocking.BlockedNumber
import io.github.alokdebnath.parlo.core.data.blocking.BlockedNumbersRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.data.typed.TypedDigitsRepository
import io.github.alokdebnath.parlo.core.model.AppearanceSettings
import io.github.alokdebnath.parlo.core.model.CallAssistantSettings
import io.github.alokdebnath.parlo.core.model.CallSettings
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactSettings
import io.github.alokdebnath.parlo.core.model.ContactSource
import io.github.alokdebnath.parlo.core.telecom.DialerRole
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** [loaded] is false until the saved settings have been read; pages show placeholders until then. */
data class SettingsUiState(
    val call: CallSettings = CallSettings(),
    val contacts: ContactSettings = ContactSettings(),
    val appearance: AppearanceSettings = AppearanceSettings(),
    val blocked: List<BlockedNumber> = emptyList(),
    val isDefaultDialer: Boolean = false,
    val accounts: List<ContactAccount> = emptyList(),
    val sources: List<ContactSource> = emptyList(),
    val voicemail: CallAssistantSettings = CallAssistantSettings(),
    val loaded: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val blocked: BlockedNumbersRepository,
    private val contacts: ContactsRepository,
    private val appIcons: AppIconSwitcher,
    private val typedDigits: TypedDigitsRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val isDefault = MutableStateFlow(DialerRole.isHeld(context))
    private val accounts = MutableStateFlow<List<ContactAccount>>(emptyList())
    private val appIconLock = Mutex()
    private val _appIcon = MutableStateFlow(AppIcon.Cradle)

    /** The launcher icon in use, read from the package manager. */
    val appIcon: StateFlow<AppIcon> = _appIcon

    val uiState: StateFlow<SettingsUiState> = combine(
        settings.callSettings,
        settings.contactSettings,
        settings.appearance,
        combine(blocked.observeBlocked(), isDefault, ::Pair),
        combine(accounts, contacts.observeSources(), settings.callAssistantSettings, ::Triple),
    ) { call, contactSettings, appearance, (blockedList, default), (accounts, sources, voicemail) ->
        SettingsUiState(
            call, contactSettings, appearance, blockedList, default, accounts, sources, voicemail, loaded = true,
        )
    }.catch { error ->
        // A failing source must not leave every page on placeholders: show defaults instead.
        Log.e(TAG, "Settings could not be read", error)
        emit(SettingsUiState(isDefaultDialer = isDefault.value, loaded = true))
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SettingsUiState(isDefaultDialer = isDefault.value),
    )

    private val backupWorking = MutableStateFlow<BackupAction?>(null)
    private val backupResults = Channel<BackupResult>(Channel.BUFFERED)

    /** The backup or restore in progress, if any; it keeps running through a rotation. */
    val working: StateFlow<BackupAction?> = backupWorking

    /** How each backup or restore ended; held until the screen is there to show it. */
    val results: Flow<BackupResult> = backupResults.receiveAsFlow()

    init {
        viewModelScope.launch { accounts.value = contacts.writableAccounts() }
        refreshAppIcon()
    }

    fun refreshRole() {
        isDefault.value = DialerRole.isHeld(context)
        refreshAppIcon()
    }

    fun updateCall(transform: (CallSettings) -> CallSettings) {
        viewModelScope.launch { settings.updateCallSettings(transform) }
    }

    /** Turning this off also forgets what was already kept: it is what the user asked not to have. */
    fun setKeepTypedDigits(keep: Boolean) {
        // One job: the setting is written before the digits go, so no save sneaks in between.
        appScope.launch {
            settings.updateCallSettings { it.copy(keepTypedDigits = keep) }
            if (!keep) typedDigits.deleteAll()
        }
    }

    fun updateContacts(transform: (ContactSettings) -> ContactSettings) {
        viewModelScope.launch { settings.updateContactSettings(transform) }
    }

    fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) {
        viewModelScope.launch { settings.updateAppearance(transform) }
    }

    private fun refreshAppIcon() {
        viewModelScope.launch { _appIcon.value = withContext(Dispatchers.IO) { appIcons.current() } }
    }

    /** Switches the launcher icon. One switch at a time; afterwards the UI shows what the system really has. */
    fun selectAppIcon(icon: AppIcon) {
        _appIcon.value = icon
        viewModelScope.launch {
            _appIcon.value = withContext(Dispatchers.IO) {
                appIconLock.withLock {
                    runCatching { appIcons.select(icon) }.onFailure { Log.e(TAG, "App icon not switched", it) }
                    appIcons.current()
                }
            }
        }
    }

    fun block(number: String) {
        viewModelScope.launch { blocked.block(number) }
    }

    fun unblock(number: String) {
        viewModelScope.launch { blocked.unblock(number) }
    }

    /** Re-blocks a number from an Undo, which can come after this screen's scope is gone. */
    fun reblock(number: String) {
        appScope.launch { blocked.block(number) }
    }

    /** Applies a settings change from an Undo, which can come after this screen's scope is gone. */
    fun updateCallDetached(transform: (CallSettings) -> CallSettings) {
        appScope.launch { settings.updateCallSettings(transform) }
    }

    /** Blocks every number in a text file, one per line; returns how many were new, or null if it could not be read. */
    suspend fun importBlocked(uri: Uri): Int? = io {
        val lines = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readLines() }
            ?: return@io null
        blocked.blockAll(lines.map { it.trim() }.filter { line -> line.any(Char::isDigit) })
    }

    /** Writes the blocked numbers to [uri]; false if it could not be written. */
    suspend fun exportBlocked(uri: Uri): Boolean = io {
        val out = context.contentResolver.openOutputStream(uri) ?: return@io false
        out.bufferedWriter().use { writer -> uiState.value.blocked.forEach { writer.appendLine(it.number) } }
        true
    } == true

    /**
     * Saves the settings to [uri], or restores them from it. Runs on the app's scope so leaving or
     * rotating the screen cannot cut a file write short.
     */
    fun runBackup(action: BackupAction, uri: Uri) {
        if (backupWorking.value != null) return
        backupWorking.value = action
        appScope.launch {
            val ok = when (action) {
                BackupAction.Saving -> backup(uri)
                BackupAction.Restoring -> restore(uri)
            }
            backupWorking.value = null
            backupResults.send(BackupResult(action, ok))
        }
    }

    private suspend fun backup(uri: Uri): Boolean = io {
        val json = settings.exportJson()
        val out = context.contentResolver.openOutputStream(uri) ?: return@io false
        out.bufferedWriter().use { it.write(json) }
        true
    } == true

    private suspend fun restore(uri: Uri): Boolean = io {
        val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: return@io false
        settings.importJson(json)
    } == true

    /** Runs file work off the main thread; null if it threw, so callers can say it failed instead of crashing. */
    private suspend fun <T> io(block: suspend () -> T?): T? = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}

private const val TAG = "SettingsViewModel"

enum class BackupAction { Saving, Restoring }

data class BackupResult(val action: BackupAction, val success: Boolean)
