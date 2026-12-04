package com.framebynavin.app.cloud

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class CreatorCloudSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val owner = inputData.getString(OWNER_KEY) ?: return Result.success()
        val generation = inputData.getLong(GENERATION_KEY, -1L)
        if (owner.isBlank() || generation < 0L) return Result.success()
        val identity = CloudWorkIdentity(owner, generation)
        if (CloudSyncManager(applicationContext).workIdentity() != identity) return Result.success()
        return when (val result = CreatorCloudSyncManager(applicationContext).syncForIdentity(identity)) {
            is CreatorCloudSyncResult.Failure -> if (result.retryable) Result.retry() else Result.success()
            else -> Result.success()
        }
    }

    companion object {
        private const val PERIODIC_WORK = "creator-cloud-sync-periodic-v123"
        private const val SOON_WORK = "creator-cloud-sync-soon-v123"
        private const val OWNER_KEY = "sync_owner_id"
        private const val GENERATION_KEY = "sync_login_generation"

        private fun workInput(identity: CloudWorkIdentity) = androidx.work.workDataOf(
            OWNER_KEY to identity.userId, GENERATION_KEY to identity.generation,
        )

        private fun constraints() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        // Account transition invalidates the generation before cancellation.
        // Already-running old requests still fail their identity checks.
        fun cancelForAccountTransition(context: Context) {
            val work = WorkManager.getInstance(context.applicationContext)
            work.cancelUniqueWork(PERIODIC_WORK)
            work.cancelUniqueWork(SOON_WORK)
        }

        fun ensurePeriodic(context: Context) {
            val identity = CloudSyncManager(context).workIdentity() ?: return
            val request = PeriodicWorkRequestBuilder<CreatorCloudSyncWorker>(6, TimeUnit.HOURS)
                .setInputData(workInput(identity))
                .setConstraints(constraints())
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun enqueueSoon(context: Context) {
            val identity = CloudSyncManager(context).workIdentity() ?: return
            val request = OneTimeWorkRequestBuilder<CreatorCloudSyncWorker>()
                .setInputData(workInput(identity))
                .setConstraints(constraints())
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                SOON_WORK,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
