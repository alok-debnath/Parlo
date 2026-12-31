package io.github.alokdebnath.parlo.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.R
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.feature.contacts.ContactsKey
import io.github.alokdebnath.parlo.feature.dialer.DialerKey
import io.github.alokdebnath.parlo.feature.messages.MessagesKey
import io.github.alokdebnath.parlo.feature.recents.RecentsKey

/** The bottom tabs, Recents first. */
internal enum class TopLevelDestination(
    val key: NavKey,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    @StringRes val label: Int,
) {
    Recents(
        RecentsKey,
        ParloIcons.ClockCounterClockwise,
        ParloIcons.ClockCounterClockwiseFill,
        R.string.nav_recents,
    ),
    Keypad(DialerKey(), ParloIcons.Keypad, ParloIcons.KeypadFill, R.string.nav_keypad),
    Contacts(ContactsKey, ParloIcons.User, ParloIcons.UserFill, R.string.nav_contacts),
    Messages(MessagesKey, ParloIcons.ChatCircleDots, ParloIcons.ChatCircleDotsFill, R.string.nav_messages),
    ;

    fun matches(key: NavKey?): Boolean = key != null && key::class == this.key::class

    companion object {
        fun of(key: NavKey?): TopLevelDestination? = entries.firstOrNull { it.matches(key) }

        /** The phone app's tabs: Messages has none once it is an app of its own. */
        fun tabs(separateMessages: Boolean): List<TopLevelDestination> =
            if (separateMessages) entries - Messages else entries
    }
}
