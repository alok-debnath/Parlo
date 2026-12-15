package io.github.alokdebnath.parlo

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.repository.RecordingsRepository
import io.github.alokdebnath.parlo.core.data.typed.TypedDigitsRepository
import io.github.alokdebnath.parlo.core.data.updates.AppUpdates
import io.github.alokdebnath.parlo.core.messaging.MessageNotifications
import io.github.alokdebnath.parlo.core.messaging.MessagingMaintenance
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class ParloApplication : Application() {
    @Inject lateinit var typedDigits: TypedDigitsRepository

    @Inject lateinit var messagingMaintenance: MessagingMaintenance

    @Inject lateinit var appUpdates: AppUpdates

    // Created at start-up so the recordings are already read when a screen asks for them.
    @Inject lateinit var recordings: RecordingsRepository

    @Inject @ApplicationScope
    lateinit var appScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // Digits typed during calls are kept for a week.
        appScope.launch { typedDigits.prune() }
        // GitHub builds: shows what the last update check found, and checks again once a day.
        appUpdates.start()
        // So the Messages channel is in the notification settings before the first message arrives.
        MessageNotifications.createChannel(this)
        // Empties old trash, re-arms scheduled messages, and fails sends that were cut off.
        appScope.launch { messagingMaintenance.run() }
        messagingMaintenance.scheduleDaily()
    }
}
