package io.github.alokdebnath.parlo

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.typed.TypedDigitsRepository
import io.github.alokdebnath.parlo.core.data.updates.AppUpdates
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class ParloApplication : Application() {
    @Inject lateinit var typedDigits: TypedDigitsRepository

    @Inject lateinit var appUpdates: AppUpdates

    @Inject @ApplicationScope
    lateinit var appScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // Digits typed during calls are kept for a week.
        appScope.launch { typedDigits.prune() }
        // GitHub builds: shows what the last update check found, and checks again once a day.
        appUpdates.start()
    }
}
