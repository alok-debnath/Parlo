package io.github.alokdebnath.parlo.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.feature.contacts.ContactDetailsKey
import io.github.alokdebnath.parlo.feature.contacts.ContactDuplicatesKey
import io.github.alokdebnath.parlo.feature.contacts.ContactEditKey
import io.github.alokdebnath.parlo.feature.contacts.ContactGroupKey
import io.github.alokdebnath.parlo.feature.contacts.ContactGroupsKey
import io.github.alokdebnath.parlo.feature.contacts.ContactTrashKey
import io.github.alokdebnath.parlo.feature.contacts.ContactsNavigator
import io.github.alokdebnath.parlo.feature.contacts.ManageContactsKey
import io.github.alokdebnath.parlo.feature.incall.CallDesignPreviewKey
import io.github.alokdebnath.parlo.feature.settings.SettingsKey
import io.github.alokdebnath.parlo.feature.settings.SettingsNavigator
import io.github.alokdebnath.parlo.feature.settings.SettingsPage
import io.github.alokdebnath.parlo.feature.settings.SettingsPageKey
import io.github.alokdebnath.parlo.flavor.FlavorFeatures

/** Tabs replace the whole stack; Back from a tab other than Recents goes to Recents first. */
internal fun NavBackStack<NavKey>.showTopLevel(key: NavKey) {
    if (size == 1 && lastOrNull() == key) return
    clear()
    add(key)
}

/** Opens the Record calls settings; nothing in a build without the recorder. */
internal fun NavBackStack<NavKey>.openRecorderSettings() {
    FlavorFeatures.recorderSettingsKey?.let(::add)
}

@Composable
internal fun rememberSettingsNavigator(backStack: NavBackStack<NavKey>, goBack: () -> Unit): SettingsNavigator =
    remember(backStack) {
        object : SettingsNavigator {
            override fun open(page: SettingsPage) {
                backStack.add(SettingsPageKey(page))
            }

            override val recordingAvailable = FlavorFeatures.RECORDING

            override fun openRecordingSettings() = backStack.openRecorderSettings()

            override fun previewCallDesign() {
                backStack.add(CallDesignPreviewKey)
            }

            override fun openVoicemail() {
                FlavorFeatures.voicemailKey?.let(backStack::add)
            }

            override fun back() = goBack()
        }
    }

@Composable
internal fun rememberContactsNavigator(backStack: NavBackStack<NavKey>, goBack: () -> Unit): ContactsNavigator =
    remember(backStack) {
        object : ContactsNavigator {
            override fun openContact(contactId: Long) {
                backStack.add(ContactDetailsKey(contactId))
            }

            override fun editContact(key: ContactEditKey) {
                backStack.add(key)
            }

            override fun openGroups() {
                backStack.add(ContactGroupsKey)
            }

            override fun openGroup(groupId: Long, title: String) {
                backStack.add(ContactGroupKey(groupId, title))
            }

            override fun openTrash() {
                backStack.add(ContactTrashKey)
            }

            override fun openManage() {
                backStack.add(ManageContactsKey)
            }

            override fun openDuplicates() {
                backStack.add(ContactDuplicatesKey)
            }

            override fun openSettings() {
                backStack.add(SettingsKey)
            }

            override fun back() = goBack()
        }
    }
