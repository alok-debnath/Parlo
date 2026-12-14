package io.github.alokdebnath.parlo.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.feature.contacts.ContactDetailsKey
import io.github.alokdebnath.parlo.feature.contacts.ContactDetailsScreen
import io.github.alokdebnath.parlo.feature.contacts.ContactDuplicatesKey
import io.github.alokdebnath.parlo.feature.contacts.ContactDuplicatesScreen
import io.github.alokdebnath.parlo.feature.contacts.ContactEditKey
import io.github.alokdebnath.parlo.feature.contacts.ContactEditScreen
import io.github.alokdebnath.parlo.feature.contacts.ContactGroupKey
import io.github.alokdebnath.parlo.feature.contacts.ContactGroupScreen
import io.github.alokdebnath.parlo.feature.contacts.ContactGroupsKey
import io.github.alokdebnath.parlo.feature.contacts.ContactGroupsScreen
import io.github.alokdebnath.parlo.feature.contacts.ContactTrashKey
import io.github.alokdebnath.parlo.feature.contacts.ContactTrashScreen
import io.github.alokdebnath.parlo.feature.contacts.ContactsKey
import io.github.alokdebnath.parlo.feature.contacts.ContactsNavigator
import io.github.alokdebnath.parlo.feature.contacts.ContactsScreen
import io.github.alokdebnath.parlo.feature.contacts.ManageContactsKey
import io.github.alokdebnath.parlo.feature.contacts.ManageContactsScreen
import io.github.alokdebnath.parlo.feature.dialer.DialerKey
import io.github.alokdebnath.parlo.feature.dialer.DialerScreen
import io.github.alokdebnath.parlo.feature.dialer.SpeedDialKey
import io.github.alokdebnath.parlo.feature.dialer.SpeedDialScreen
import io.github.alokdebnath.parlo.feature.incall.CallDesignPreviewKey
import io.github.alokdebnath.parlo.feature.incall.CallDesignPreviewScreen
import io.github.alokdebnath.parlo.feature.onboarding.OnboardingKey
import io.github.alokdebnath.parlo.feature.onboarding.OnboardingScreen
import io.github.alokdebnath.parlo.feature.recents.CallDetailsKey
import io.github.alokdebnath.parlo.feature.recents.CallDetailsScreen
import io.github.alokdebnath.parlo.feature.recents.RecentsKey
import io.github.alokdebnath.parlo.feature.recents.RecentsScreen
import io.github.alokdebnath.parlo.feature.recordings.RecordingsKey
import io.github.alokdebnath.parlo.feature.recordings.RecordingsScreen
import io.github.alokdebnath.parlo.feature.recordings.VoiceMessagesKey
import io.github.alokdebnath.parlo.feature.recordings.VoiceMessagesScreen
import io.github.alokdebnath.parlo.feature.search.SearchKey
import io.github.alokdebnath.parlo.feature.search.SearchScreen
import io.github.alokdebnath.parlo.feature.settings.SettingsKey
import io.github.alokdebnath.parlo.feature.settings.SettingsNavigator
import io.github.alokdebnath.parlo.feature.settings.SettingsPageKey
import io.github.alokdebnath.parlo.feature.settings.SettingsPageScreen
import io.github.alokdebnath.parlo.feature.settings.SettingsScreen
import io.github.alokdebnath.parlo.flavor.FlavorFeatures
import io.github.alokdebnath.parlo.flavor.FlavorFeatures.flavorEntries

/** Registers every screen of the app. */
internal fun EntryProviderScope<NavKey>.parloEntries(
    backStack: NavBackStack<NavKey>,
    goBack: () -> Unit,
    contactsNavigator: ContactsNavigator,
    settingsNavigator: SettingsNavigator,
) {
    val addContact: (String) -> Unit = { number -> contactsNavigator.editContact(ContactEditKey(phone = number)) }

    entry<DialerKey>(metadata = ScreenTransitions.tab) { key ->
        DialerScreen(
            initialNumber = key.initialNumber,
            onOpenSettings = contactsNavigator::openSettings,
            onOpenSpeedDial = { backStack.add(SpeedDialKey) },
            onAddContact = addContact,
            onOpenContact = contactsNavigator::openContact,
            onOpenSearch = { backStack.add(SearchKey) },
        )
    }
    entry<SearchKey> {
        SearchScreen(onBack = goBack, onOpenContact = contactsNavigator::openContact)
    }
    entry<SpeedDialKey> { SpeedDialScreen(onBack = goBack) }
    entry<RecentsKey>(metadata = ScreenTransitions.tab) {
        RecentsScreen(
            onOpenDetails = { number -> backStack.add(CallDetailsKey(number)) },
            onOpenSettings = contactsNavigator::openSettings,
            onOpenKeypad = { backStack.showTopLevel(DialerKey()) },
            onOpenRecordingSettings = backStack::openRecorderSettings,
            onOpenRecordings = if (FlavorFeatures.RECORDING) {
                { backStack.add(RecordingsKey) }
            } else {
                null
            },
            onOpenVoiceMessages = if (FlavorFeatures.VOICEMAIL) {
                { backStack.add(VoiceMessagesKey) }
            } else {
                null
            },
        )
    }
    entry<CallDetailsKey> { key ->
        CallDetailsScreen(
            number = key.number,
            onBack = goBack,
            onOpenContact = contactsNavigator::openContact,
            onAddContact = addContact,
        )
    }
    entry<ContactsKey>(metadata = ScreenTransitions.tab) {
        ContactsScreen(navigator = contactsNavigator)
    }
    entry<ContactDetailsKey> { key ->
        ContactDetailsScreen(contactId = key.contactId, navigator = contactsNavigator)
    }
    entry<ContactEditKey> { key ->
        ContactEditScreen(
            key = key,
            navigator = contactsNavigator,
            onSaved = { id ->
                backStack.removeLastOrNull()
                if (key.contactId == null) backStack.add(ContactDetailsKey(id))
            },
        )
    }
    entry<ContactGroupsKey> { ContactGroupsScreen(navigator = contactsNavigator) }
    entry<ContactGroupKey> { key -> ContactGroupScreen(key.groupId, key.title, contactsNavigator) }
    entry<ContactTrashKey> { ContactTrashScreen(navigator = contactsNavigator) }
    entry<ManageContactsKey> { ManageContactsScreen(navigator = contactsNavigator) }
    entry<ContactDuplicatesKey> { ContactDuplicatesScreen(navigator = contactsNavigator) }
    entry<RecordingsKey> { RecordingsScreen(onBack = goBack) }
    entry<VoiceMessagesKey> { VoiceMessagesScreen(onBack = goBack) }
    entry<OnboardingKey> {
        OnboardingScreen(
            offerRecording = FlavorFeatures.RECORDING,
            onFinished = { setUpRecording ->
                backStack.showTopLevel(RecentsKey)
                if (setUpRecording) backStack.openRecorderSettings()
            },
        )
    }
    entry<CallDesignPreviewKey> { CallDesignPreviewScreen(onBack = goBack) }
    entry<SettingsKey> { SettingsScreen(navigator = settingsNavigator) }
    entry<SettingsPageKey> { key -> SettingsPageScreen(page = key.page, navigator = settingsNavigator) }
    flavorEntries(
        onBack = goBack,
        onOpenRecordings = { backStack.add(RecordingsKey) },
        onOpenVoiceMessages = { backStack.add(VoiceMessagesKey) },
        navigate = { backStack.add(it) },
    )
}
