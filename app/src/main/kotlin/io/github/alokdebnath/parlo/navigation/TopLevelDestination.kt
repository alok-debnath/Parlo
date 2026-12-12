package io.github.alokdebnath.parlo.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhoneCallback
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.R
import io.github.alokdebnath.parlo.feature.contacts.ContactsKey
import io.github.alokdebnath.parlo.feature.dialer.DialerKey
import io.github.alokdebnath.parlo.feature.recents.RecentsKey

/** The bottom tabs, in One UI's order. Recordings live inside Recents, as in One UI. */
internal enum class TopLevelDestination(val key: NavKey, val icon: ImageVector, @StringRes val label: Int) {
    Keypad(DialerKey(), Icons.Outlined.Dialpad, R.string.nav_keypad),
    Recents(RecentsKey, Icons.Outlined.PhoneCallback, R.string.nav_recents),
    Contacts(ContactsKey, Icons.Outlined.Person, R.string.nav_contacts),
    ;

    fun matches(key: NavKey?): Boolean = key != null && key::class == this.key::class

    companion object {
        fun of(key: NavKey?): TopLevelDestination? = entries.firstOrNull { it.matches(key) }
    }
}
