package io.github.alokdebnath.parlo.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.blocking.BlockedNumber
import io.github.alokdebnath.parlo.core.data.blocking.BlockedNumbersRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.AppearanceSettings
import io.github.alokdebnath.parlo.core.model.CallSettings
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactSettings
import io.github.alokdebnath.parlo.core.model.ContactSource
import io.github.alokdebnath.parlo.core.telecom.DialerRole
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val call: CallSettings = CallSettings(),
    val contacts: ContactSettings = ContactSettings(),
    val appearance: AppearanceSettings = AppearanceSettings(),
    val blocked: List<BlockedNumber> = emptyList(),
    val isDefaultDialer: Boolean = false,
    val accounts: List<ContactAccount> = emptyList(),
    val sources: List<ContactSource> = emptyList(),
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val blocked: BlockedNumbersRepository,
    private val contacts: ContactsRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val isDefault = MutableStateFlow(DialerRole.isHeld(context))
    private val accounts = MutableStateFlow<List<ContactAccount>>(emptyList())

    val uiState: StateFlow<SettingsUiState> = combine(
        settings.callSettings,
        settings.contactSettings,
        settings.appearance,
        combine(blocked.observeBlocked(), isDefault, ::Pair),
        combine(accounts, contacts.observeSources(), ::Pair),
    ) { call, contactSettings, appearance, (blockedList, default), (accounts, sources) ->
        SettingsUiState(call, contactSettings, appearance, blockedList, default, accounts, sources)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        viewModelScope.launch { accounts.value = contacts.writableAccounts() }
    }

    fun refreshRole() {
        isDefault.value = DialerRole.isHeld(context)
    }

    fun updateCall(transform: (CallSettings) -> CallSettings) {
        viewModelScope.launch { settings.updateCallSettings(transform) }
    }

    fun updateContacts(transform: (ContactSettings) -> ContactSettings) {
        viewModelScope.launch { settings.updateContactSettings(transform) }
    }

    fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) {
        viewModelScope.launch { settings.updateAppearance(transform) }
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

    /** Blocks every number in a text file, one per line; returns how many were new. */
    suspend fun importBlocked(uri: Uri): Int = withContext(Dispatchers.IO) {
        val lines = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readLines() }.orEmpty()
        blocked.blockAll(lines.map { it.trim() }.filter { line -> line.any(Char::isDigit) })
    }

    suspend fun exportBlocked(uri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { out ->
            uiState.value.blocked.forEach { out.appendLine(it.number) }
        }
    }

    suspend fun backup(uri: Uri) = withContext(Dispatchers.IO) {
        val json = settings.exportJson()
        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
    }

    suspend fun restore(uri: Uri): Boolean {
        val json = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        } ?: return false
        return settings.importJson(json)
    }
}
