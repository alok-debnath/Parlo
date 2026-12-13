package io.github.alokdebnath.parlo.feature.contacts

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object ContactsKey : NavKey

@Serializable
data class ContactDetailsKey(val contactId: Long) : NavKey

/**
 * The contact editor. [contactId] null creates a contact; [phone] and [name] prefill a new one
 * (from "Add to contacts" or another app); [profile] edits the user's own card.
 */
@Serializable
data class ContactEditKey(
    val contactId: Long? = null,
    val phone: String? = null,
    val name: String? = null,
    val email: String? = null,
    val profile: Boolean = false,
) : NavKey

@Serializable
data object ContactGroupsKey : NavKey

@Serializable
data class ContactGroupKey(val groupId: Long, val title: String) : NavKey

@Serializable
data object ContactTrashKey : NavKey

@Serializable
data object ContactDuplicatesKey : NavKey

@Serializable
data object ManageContactsKey : NavKey

/** Where the contacts screens can go; the app wires these to its back stack. */
interface ContactsNavigator {
    fun openContact(contactId: Long)
    fun editContact(key: ContactEditKey)
    fun openGroups()
    fun openGroup(groupId: Long, title: String)
    fun openManage()
    fun openTrash()
    fun openDuplicates()
    fun openSettings()
    fun back()
}
