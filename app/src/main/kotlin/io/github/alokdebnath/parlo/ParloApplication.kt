package io.github.alokdebnath.parlo

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.typed.TypedDigitsRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class ParloApplication : Application() {
    @Inject lateinit var typedDigits: TypedDigitsRepository

    @Inject @ApplicationScope
    lateinit var appScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // Digits typed during calls are kept for a week.
        appScope.launch { typedDigits.prune() }
    }
}
