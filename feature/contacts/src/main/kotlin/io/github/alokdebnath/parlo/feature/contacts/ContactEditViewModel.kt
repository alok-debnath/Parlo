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
import io.github.alokdebnath.parlo.core.model.ContactSettings
import io.github.alokdebnath.parlo.core.model.LabeledValue
import io.github.alokdebnath.parlo.core.model.StructuredName
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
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
    private val _uiState = MutableStateFlow(firstState())
    val uiState: StateFlow<ContactEditUiState> = _uiState.asStateFlow()

    /** Set once the user picks an account, so a late account list never overrides the choice. */
    private var accountChosen = false

    init {
        viewModelScope.launch {
            val accounts = contacts.writableAccounts()
            val contactSettings = settings.contactSettings.first()
            val existing = key.contactId?.let { contacts.loadDraft(it) }
            val photo = key.contactId?.let { contacts.observeContact(it).first()?.photoUri }
            val groupList = groups.observeGroups().first()
            _uiState.update { it.arrived(accounts, contactSettings, existing, photo, groupList) }
        }
    }

    /**
     * The first frame: a new contact opens as the real form at once, and so does an edit of a contact whose draft
     * the details page already read. Only what needs a slow query (accounts, groups, the photo) fills in later;
     * the form is a skeleton only when nothing is known yet.
     */
    private fun firstState(): ContactEditUiState {
        val saved = settings.snapshot.value?.contacts
        val cached = key.contactId?.let(contacts::cachedDraft)
        if (saved == null || (key.contactId != null && cached == null)) {
            return ContactEditUiState(isNew = key.contactId == null)
        }
        val draft =
            cached
                ?: newDraft(
                    if (saved.askForAccount) {
                        ContactAccount.Device
                    } else {
                        saved.defaultAccount
                            ?: ContactAccount.Device
                    },
                )
        return ContactEditUiState(
            loading = false,
            isNew = cached == null,
            draft = draft.copy(isProfile = key.profile),
            rememberAccount = !saved.askForAccount,
        )
    }

    private fun newDraft(target: ContactAccount) = ContactDraft(
        account = target.takeUnless { it.isDevice },
        isProfile = key.profile,
        name = StructuredName(given = key.name.orEmpty()),
        phones = listOf(LabeledValue(key.phone.orEmpty(), Phone.TYPE_MOBILE)),
        emails = key.email?.let { listOf(LabeledValue(it, Email.TYPE_HOME)) }.orEmpty(),
    )

    /** Folds in what the slow queries found; whatever the user already changed stays as they left it. */
    private fun ContactEditUiState.arrived(
        accounts: List<ContactAccount>,
        saved: ContactSettings,
        existing: ContactDraft?,
        photo: Any?,
        groupList: List<ContactGroup>,
    ): ContactEditUiState {
        // Asking each time starts on the phone; otherwise the remembered place, if it still exists.
        val target = if (saved.askForAccount) {
            ContactAccount.Device
        } else {
            ContactAccount.saveTarget(saved.defaultAccount, accounts)
        }
        val fresh = when {
            loading -> existing ?: newDraft(target)
            existing != null && !changed -> existing
            else -> draft
        }
        val isNewContact = if (loading) existing == null else isNew
        val placed = if (isNewContact &&
            !accountChosen
        ) {
            fresh.copy(account = target.takeUnless { it.isDevice })
        } else {
            fresh
        }
        return copy(
            loading = false,
            isNew = isNewContact,
            draft = placed.copy(isProfile = key.profile),
            photoPreview = if (draft.photo == PhotoChange.Keep) photo else photoPreview,
            accounts = accounts,
            groups = groupList,
            askForAccount = isNewContact && !key.profile && saved.askForAccount && accounts.size > 1,
            // Independent of askForAccount above: with one account and asking on, nothing is
            // shown and nothing is remembered.
            rememberAccount = !saved.askForAccount,
        )
    }

    fun update(transform: (ContactDraft) -> ContactDraft) = _uiState.update {
        it.copy(draft = transform(it.draft), changed = true)
    }

    fun setAccount(account: ContactAccount) {
        accountChosen = true
        update { it.copy(account = account.takeUnless(ContactAccount::isDevice)) }
    }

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
            try {
                settings.updateContactSettings { it.copy(defaultAccount = draft.account ?: ContactAccount.Device) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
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
