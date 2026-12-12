package io.github.alokdebnath.parlo.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.R
import io.github.alokdebnath.parlo.feature.contacts.ContactsKey
import io.github.alokdebnath.parlo.feature.dialer.DialerKey
import io.github.alokdebnath.parlo.feature.recents.RecentsKey
import io.github.alokdebnath.parlo.feature.recordings.RecordingsKey

/** The bottom tabs, in One UI's order: Keypad, Recents, Contacts, then Parlo's Recordings. */
internal enum class TopLevelDestination(val key: NavKey, val icon: ImageVector, @StringRes val label: Int) {
    Keypad(DialerKey(), Icons.Filled.Dialpad, R.string.nav_keypad),
    Recents(RecentsKey, Icons.Filled.History, R.string.nav_recents),
    Contacts(ContactsKey, Icons.Filled.Contacts, R.string.nav_contacts),
    Recordings(RecordingsKey, Icons.Filled.GraphicEq, R.string.nav_recordings),
    ;

    fun matches(key: NavKey?): Boolean = key != null && key::class == this.key::class

    companion object {
        fun of(key: NavKey?): TopLevelDestination? = entries.firstOrNull { it.matches(key) }
    }
}
