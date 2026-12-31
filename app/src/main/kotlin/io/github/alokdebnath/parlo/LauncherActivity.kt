package io.github.alokdebnath.parlo

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.os.Bundle
import io.github.alokdebnath.parlo.core.messaging.MessagingLaunch

/**
 * What the launcher icons open (every launcher alias in the manifest points here). It only opens
 * [MainActivity] by its own name, in MainActivity's own task, and closes. The Messages icon opens
 * [MessagesActivity] instead when the user made Messages an app of its own.
 *
 * Why not point the aliases at MainActivity: switching the icon or the names disables the alias the
 * app was opened from, and Android then closes every task that alias started, so the app would
 * vanish the moment the user picked a new icon (in Settings, or halfway through the first-run
 * setup). This activity has no task affinity of its own, so its task holds nothing but itself.
 */
class LauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val alias = intent.component?.className?.substringAfterLast('.').orEmpty()
        val (target, action) = when {
            alias.startsWith(CONTACTS_ALIAS_PREFIX) -> MainActivity::class.java to MainActivity.ACTION_SHOW_CONTACTS
            alias.startsWith(MESSAGES_ALIAS_PREFIX) -> messagesActivity() to MessagingLaunch.ACTION_SHOW_MESSAGES
            else -> MainActivity::class.java to Intent.ACTION_MAIN
        }
        // No animation of its own: the launcher's open animation is the only one the user sees,
        // instead of Android sliding from this hand-off to the app as if a second page opened.
        startActivity(
            Intent(this, target)
                .setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle(),
        )
        finish()
    }

    private companion object {
        /** Class-name prefix of the Contacts launcher aliases (`ContactsCradle`, `ContactsCradleSystem`, ...). */
        const val CONTACTS_ALIAS_PREFIX = "Contacts"

        /** Class-name prefix of the Messages launcher aliases (`MessagesCradle`, `MessagesCradleSystem`, ...). */
        const val MESSAGES_ALIAS_PREFIX = "Messages"
    }
}
