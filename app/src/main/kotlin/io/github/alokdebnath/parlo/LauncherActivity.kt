package io.github.alokdebnath.parlo

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * What the launcher icons open (every launcher alias in the manifest points here). It only opens
 * [MainActivity] by its own name, in MainActivity's own task, and closes.
 *
 * Why not point the aliases at MainActivity: switching the icon or the names disables the alias the
 * app was opened from, and Android then closes every task that alias started, so the app would
 * vanish the moment the user picked a new icon (in Settings, or halfway through the first-run
 * setup). This activity has no task affinity of its own, so its task holds nothing but itself.
 */
class LauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val contacts = intent.component?.className?.substringAfterLast('.')?.startsWith(CONTACTS_ALIAS_PREFIX) == true
        startActivity(
            Intent(this, MainActivity::class.java)
                .setAction(if (contacts) MainActivity.ACTION_SHOW_CONTACTS else Intent.ACTION_MAIN)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
    }

    private companion object {
        /** Class-name prefix of the Contacts launcher aliases (`ContactsCradle`, `ContactsCradleSystem`, ...). */
        const val CONTACTS_ALIAS_PREFIX = "Contacts"
    }
}
