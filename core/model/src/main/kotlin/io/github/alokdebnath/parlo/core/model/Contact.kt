package io.github.alokdebnath.parlo.core.model

/** A contact as the list shows it. */
data class ContactSummary(
    val id: Long,
    val lookupKey: String,
    val name: String,
    /** The name sorted by family name first, for "sort by last name". */
    val nameAlternative: String,
    val photoUri: String?,
    val starred: Boolean,
    val hasPhoneNumber: Boolean,
    /** How the name sounds, as typed in the contact's phonetic name fields; empty when there is none. */
    val phoneticName: String = "",
)

/** One phone number of a contact, for search and T9 matching. */
data class ContactPhone(
    val contactId: Long,
    val number: String,
    /** Digits only, for matching typed digits. */
    val digits: String,
)

/** Everything about one contact, for the details and edit screens. */
data class ContactDetails(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val name: StructuredName,
    val nickname: String,
    val photoUri: String?,
    val starred: Boolean,
    val ringtoneUri: String?,
    val sendToVoicemail: Boolean,
    val phones: List<LabeledValue>,
    val emails: List<LabeledValue>,
    val addresses: List<LabeledValue>,
    val events: List<LabeledValue>,
    val websites: List<String>,
    val relations: List<LabeledValue>,
    val organization: Organization,
    val note: String,
    val groupIds: Set<Long>,
    /** The raw contacts (one per account) this contact combines. */
    val rawContacts: List<RawContactRef>,
)

data class StructuredName(
    val prefix: String = "",
    val given: String = "",
    val middle: String = "",
    val family: String = "",
    val suffix: String = "",
    val phoneticGiven: String = "",
    val phoneticFamily: String = "",
) {
    val isEmpty: Boolean
        get() = listOf(prefix, given, middle, family, suffix, phoneticGiven, phoneticFamily).all { it.isBlank() }

    fun display(): String = listOf(prefix, given, middle, family, suffix).filter { it.isNotBlank() }.joinToString(" ")
}

data class Organization(val company: String = "", val title: String = "", val department: String = "") {
    val isEmpty: Boolean get() = company.isBlank() && title.isBlank() && department.isBlank()
}

/**
 * A value with Android's type for it: a phone number and "Mobile", an email and "Work".
 * [type] is the ContactsContract type constant; [label] is used when the type is custom.
 */
data class LabeledValue(val value: String, val type: Int, val label: String? = null, val isPrimary: Boolean = false)

data class RawContactRef(val id: Long, val account: ContactAccount)

/** Where contacts are stored: the phone itself, a SIM, or an account such as Google. */
data class ContactAccount(val name: String?, val type: String?, val label: String) {
    val isDevice: Boolean get() = name == null && type == null

    /** Identifies the account regardless of its label, for settings. */
    val key: String get() = "${type.orEmpty()}/${name.orEmpty()}"

    companion object {
        /** The phone itself, with no account. */
        val Device = ContactAccount(null, null, "")

        /**
         * Where a new contact goes: [remembered] if it is still one of [available] (matched by
         * [key], so a changed label doesn't matter), otherwise the phone.
         */
        fun saveTarget(remembered: ContactAccount?, available: List<ContactAccount>): ContactAccount =
            remembered?.let { wanted -> available.firstOrNull { it.key == wanted.key } } ?: Device
    }
}

/** Where some contacts come from, and how many. */
data class ContactSource(val account: ContactAccount, val contactCount: Int)

data class ContactGroup(val id: Long, val title: String, val account: ContactAccount, val memberCount: Int)

/** A contact moved to Parlo's trash, restorable for 30 days. */
data class TrashedContact(val id: Long, val name: String, val deletedAtMillis: Long)

/** Contacts that look like the same person. */
data class DuplicateSet(val contacts: List<ContactSummary>, val reason: DuplicateReason)

enum class DuplicateReason { SameName, SameNumber }
