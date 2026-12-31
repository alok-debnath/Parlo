package io.github.alokdebnath.parlo

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Bundle
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Messages as an app of its own, when the user chose that in Settings: a second window, with its
 * own place in the recent apps, that holds only the messages.
 */
@AndroidEntryPoint
class MessagesActivity : MainActivity() {
    override val messagesOnly = true
}

/**
 * The way into the messages from outside: notifications, conversation shortcuts, sms: links and
 * things shared into Parlo. It passes the intent on to [MessagesActivity] or, when messages are a
 * tab, to [MainActivity], and closes. Chosen here, as it opens, because a notification or a
 * shortcut made earlier has to follow a setting changed since.
 */
class MessagesEntryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val access = intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
        startActivity(
            Intent(intent)
                .setClass(this, messagesActivity())
                // Passes on the right to read a shared file, which this activity loses as it closes.
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or access),
            ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle(),
        )
        finish()
    }
}

/** The activity the messages open in. Waits for the settings if the process has only just started. */
internal fun Context.messagesActivity(): Class<out Activity> {
    val settings = EntryPointAccessors.fromApplication(this, MessagesEntryPoint::class.java).settings()
    val saved = settings.snapshot.value ?: runBlocking {
        withTimeoutOrNull(SETTINGS_LIMIT_MILLIS) { settings.snapshot.filterNotNull().first() }
    }
    return if (saved?.appearance?.separateMessages == true) MessagesActivity::class.java else MainActivity::class.java
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface MessagesEntryPoint {
    fun settings(): SettingsRepository
}

/** The longest an opening app waits for its settings; they take a few milliseconds to read. */
private const val SETTINGS_LIMIT_MILLIS = 1_000L
