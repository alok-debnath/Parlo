package io.github.alokdebnath.parlo.feature.contacts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.contacts.ContactDraft
import io.github.alokdebnath.parlo.core.data.contacts.ContactGroupsRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.data.contacts.PhotoChange
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.ContactGroup
import io.github.alokdebnath.parlo.core.model.LabeledValue
import io.github.alokdebnath.parlo.core.model.StructuredName
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ContactEditUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val draft: ContactDraft = ContactDraft(),
    /** The photo shown while editing: the saved one, or a newly picked one. */
    val photoPreview: Any? = null,
    val accounts: List<ContactAccount> = emptyList(),
    val groups: List<ContactGroup> = emptyList(),
    val saving: Boolean = false,
    val changed: Boolean = false,
    /** Open the account picker as the editor opens: the user asked to choose each time. */
    val askForAccount: Boolean = false,
    /** Remember where this contact is saved as the place for the next one. */
    val rememberAccount: Boolean = true,
)

@HiltViewModel(assistedFactory = ContactEditViewModel.Factory::class)
class ContactEditViewModel @AssistedInject constructor(
    @Assisted private val key: ContactEditKey,
    @ApplicationContext private val context: Context,
    private val contacts: ContactsRepository,
    private val groups: ContactGroupsRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ContactEditUiState())
    val uiState: StateFlow<ContactEditUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val accounts = contacts.writableAccounts()
            val contactSettings = settings.contactSettings.first()
            // Asking each time starts on the phone; otherwise the remembered place, if it still exists.
            val target = if (contactSettings.askForAccount) {
                ContactAccount.Device
            } else {
                ContactAccount.saveTarget(contactSettings.defaultAccount, accounts)
            }
            val existing = key.contactId?.let { contacts.loadDraft(it) }
            val photo = key.contactId?.let { contacts.observeContact(it).first()?.photoUri }
            val draft = existing ?: ContactDraft(
                account = target.takeUnless { it.isDevice },
                isProfile = key.profile,
                name = StructuredName(given = key.name.orEmpty()),
                phones = listOf(LabeledValue(key.phone.orEmpty(), Phone.TYPE_MOBILE)),
                emails = key.email?.let { listOf(LabeledValue(it, Email.TYPE_HOME)) }.orEmpty(),
            )
            _uiState.value = ContactEditUiState(
                loading = false,
                isNew = existing == null,
                draft = draft.copy(isProfile = key.profile),
                photoPreview = photo,
                accounts = accounts,
                groups = groups.observeGroups().first(),
                askForAccount = existing == null && !key.profile && contactSettings.askForAccount && accounts.size > 1,
                // Independent of askForAccount above: with one account and asking on, nothing is
                // shown and nothing is remembered.
                rememberAccount = !contactSettings.askForAccount,
            )
        }
    }

    fun update(transform: (ContactDraft) -> ContactDraft) = _uiState.update {
        it.copy(draft = transform(it.draft), changed = true)
    }

    fun setAccount(account: ContactAccount) = update { it.copy(account = account.takeUnless(ContactAccount::isDevice)) }

    fun setPhoto(uri: Uri) {
        viewModelScope.launch {
            val jpeg = withContext(Dispatchers.Default) { loadJpeg(uri) } ?: return@launch
            _uiState.update {
                it.copy(draft = it.draft.copy(photo = PhotoChange.Set(jpeg)), photoPreview = uri, changed = true)
            }
        }
    }

    fun removePhoto() = _uiState.update {
        it.copy(draft = it.draft.copy(photo = PhotoChange.Remove), photoPreview = null, changed = true)
    }

    /** Saves and returns the contact id, or null if saving failed or there was nothing to save. */
    suspend fun save(): Long? {
        val draft = _uiState.value.draft
        if (draft.isEmpty) return null
        _uiState.update { it.copy(saving = true) }
        val id = contacts.save(draft)
        _uiState.update { it.copy(saving = false, changed = id == null) }
        // Where a new contact was saved becomes the default for the next one, as on One UI.
        if (id != null && _uiState.value.isNew && !draft.isProfile && _uiState.value.rememberAccount) {
            // The contact is saved either way; a failed settings write only loses the reminder.
            runCatching {
                settings.updateContactSettings { it.copy(defaultAccount = draft.account ?: ContactAccount.Device) }
            }
        }
        return id
    }

    /** Scales the picked image to at most 720 px and encodes it as JPEG, as Android stores contact photos. */
    private fun loadJpeg(uri: Uri): ByteArray? = runCatching {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) {
                decoder,
                info,
                _,
            ->
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > MAX_PHOTO_PX) {
                val scale = MAX_PHOTO_PX.toFloat() / longest
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
    }.getOrNull()

    @AssistedFactory
    interface Factory {
        fun create(key: ContactEditKey): ContactEditViewModel
    }

    private companion object {
        const val MAX_PHOTO_PX = 720
        const val JPEG_QUALITY = 90
    }
}
