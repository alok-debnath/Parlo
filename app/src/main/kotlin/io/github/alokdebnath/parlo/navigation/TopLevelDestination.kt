package io.github.alokdebnath.parlo.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.R
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.feature.contacts.ContactsKey
import io.github.alokdebnath.parlo.feature.dialer.DialerKey
import io.github.alokdebnath.parlo.feature.recents.RecentsKey

/** The bottom tabs, in One UI's order. Recordings live inside Recents, as in One UI. */
internal enum class TopLevelDestination(
    val key: NavKey,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    @StringRes val label: Int,
) {
    Keypad(DialerKey(), ParloIcons.DotsNine, ParloIcons.DotsNine, R.string.nav_keypad),
    Recents(
        RecentsKey,
        ParloIcons.ClockCounterClockwise,
        ParloIcons.ClockCounterClockwiseFill,
        R.string.nav_recents,
    ),
    Contacts(ContactsKey, ParloIcons.User, ParloIcons.UserFill, R.string.nav_contacts),
    ;

    fun matches(key: NavKey?): Boolean = key != null && key::class == this.key::class

    companion object {
        fun of(key: NavKey?): TopLevelDestination? = entries.firstOrNull { it.matches(key) }
    }
}
