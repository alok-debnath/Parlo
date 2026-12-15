package io.github.alokdebnath.parlo.core.messaging

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/** Daily [MessagingMaintenance]: old trash, old codes and offers, and stuck sends, even when the app isn't opened. */
internal class MessagingUpkeepWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun maintenance(): MessagingMaintenance
    }

    override suspend fun doWork(): Result {
        EntryPointAccessors.fromApplication(applicationContext, Access::class.java).maintenance().runDaily()
        return Result.success()
    }

    companion object {
        private const val NAME = "parlo-messaging-upkeep"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<MessagingUpkeepWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
