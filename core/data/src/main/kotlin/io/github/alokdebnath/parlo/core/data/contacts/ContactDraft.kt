package io.github.alokdebnath.parlo.core.data.contacts

import io.github.alokdebnath.parlo.core.model.ContactAccount
import io.github.alokdebnath.parlo.core.model.LabeledValue
import io.github.alokdebnath.parlo.core.model.Organization
import io.github.alokdebnath.parlo.core.model.StructuredName

/** The editable fields of one raw contact, as the edit screen works on them. */
data class ContactDraft(
    /** The raw contact being edited; null for a new contact. */
    val rawContactId: Long? = null,
    /** Where a new contact is saved; null is the device. Ignored when editing. */
    val account: ContactAccount? = null,
    val isProfile: Boolean = false,
    val name: StructuredName = StructuredName(),
    val nickname: String = "",
    val phones: List<LabeledValue> = emptyList(),
    val emails: List<LabeledValue> = emptyList(),
    val addresses: List<LabeledValue> = emptyList(),
    val events: List<LabeledValue> = emptyList(),
    val websites: List<String> = emptyList(),
    val relations: List<LabeledValue> = emptyList(),
    val organization: Organization = Organization(),
    val note: String = "",
    val groupIds: Set<Long> = emptySet(),
    val photo: PhotoChange = PhotoChange.Keep,
    val starred: Boolean = false,
) {
    val isEmpty: Boolean
        get() = name.isEmpty &&
            nickname.isBlank() &&
            phones.none { it.value.isNotBlank() } &&
            emails.none { it.value.isNotBlank() } &&
            organization.isEmpty
}

sealed interface PhotoChange {
    data object Keep : PhotoChange
    data object Remove : PhotoChange

    /** A new photo, as JPEG bytes. */
    class Set(val jpeg: ByteArray) : PhotoChange
}
