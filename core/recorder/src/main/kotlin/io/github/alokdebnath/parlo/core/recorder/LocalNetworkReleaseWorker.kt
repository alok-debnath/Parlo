package io.github.alokdebnath.parlo.core.recorder

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/**
 * Takes back Parlo's local network access once the user switched "Restart recording by itself"
 * off (or moved to another way). Revoking a runtime permission ends the app's process, so this
 * waits until Parlo is out of sight and no call is under way, trying again now and then until it
 * can. Its own process ends with the revoke; WorkManager then runs it once more, finds nothing to
 * do, and finishes.
 */
internal class LocalNetworkReleaseWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun recorder(): RecorderManager
    }

    override suspend fun doWork(): Result {
        val recorder = EntryPointAccessors.fromApplication(applicationContext, Access::class.java).recorder()
        return when {
            recorder.releaseLocalNetwork() -> Result.success()
            runAttemptCount + 1 < MAX_ATTEMPTS -> Result.retry()
            else -> Result.failure()
        }
    }

    companion object {
        private const val WORK_NAME = "release_local_network"
        private const val FIRST_TRY_MINUTES = 1L
        private const val RETRY_MINUTES = 15L

        /** About a day of tries; the next change of the setting starts over. */
        private const val MAX_ATTEMPTS = 96

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<LocalNetworkReleaseWorker>()
                .setInitialDelay(FIRST_TRY_MINUTES, TimeUnit.MINUTES)
                .setBackoffCriteria(BackoffPolicy.LINEAR, RETRY_MINUTES, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
