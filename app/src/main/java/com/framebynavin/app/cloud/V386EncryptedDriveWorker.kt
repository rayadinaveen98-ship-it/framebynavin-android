package com.framebynavin.app.cloud

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.framebynavin.app.data.V382RecoveryEvidenceGuard
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Release gate stays closed until explicit activation UI and two-account device QA. */
internal object V386DriveReleaseGate {
    const val CERTIFIED = false
}

/** Scheduled upload only; never restores. No immediate retry after uncertain create. */
class V386EncryptedDriveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!V386DriveReleaseGate.CERTIFIED) return@withContext Result.success()
        val app = applicationContext
        val state = V384DriveBackupState(app)
        val vault = V385DrivePassphraseVault(app)
        val userId = inputData.getString("account") ?: return@withContext Result.success()
        val generation = inputData.getLong("generation", -1L)
        val cadence = runCatching { V383DriveCadence.valueOf(inputData.getString("cadence").orEmpty()) }
            .getOrNull() ?: return@withContext Result.success()
        val expected = V384DriveBackupState.Identity(userId, generation)

        fun requireEligible() {
            check(V386DriveReleaseGate.CERTIFIED && cadence != V383DriveCadence.OFF)
            check(state.identity() == expected && state.read(expected).draft == cadence)
            check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
            check(vault.isReady(expected))
        }

        try {
            requireEligible()
            val authorization = V386DriveAuthorization(app)
            val grant = authorization.silentlyAuthorize(expected)
            CloudSyncManager(app).withFreshSession { session ->
                requireEligible()
                check(session.userId == userId)
                val bound = authorization.bind(expected, session, grant)
                val guarded = object : V383AccountBoundDriveTransport {
                    override suspend fun requireCurrentAccount(expectedUserId: String) {
                        requireEligible()
                        bound.requireCurrentAccount(expectedUserId)
                        requireEligible()
                    }
                    override suspend fun createEncryptedCopy(name: String, source: File): String {
                        requireEligible()
                        return bound.createEncryptedCopy(name, source)
                    }
                    override suspend fun downloadEncryptedCopy(fileId: String, consume: suspend (InputStream) -> Unit) {
                        requireEligible()
                        bound.downloadEncryptedCopy(fileId, consume)
                    }
                }
                val secret = vault.open(expected)
                try {
                    val receipt = V383EncryptedDriveTransfer(app).createVerifiedCopy(userId, generation, secret, guarded)
                    requireEligible()
                    state.recordVerified(expected, receipt)
                } finally { secret.fill('\u0000') }
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A remote file may exist after an interrupted create. Do not immediately
            // replay it; the next periodic run is a new copy, not a retry of this one.
            Result.failure()
        }
    }
}

/** No call site may activate this until a distinct owner-approved authorization flow. */
internal object V386EncryptedDriveScheduler {
    private const val WORK = "backlot-encrypted-drive-periodic-v1"

    fun activate(context: Context, expected: V384DriveBackupState.Identity, cadence: V383DriveCadence,
                 ownerExplicitlyActivated: Boolean, verifiedAuthorization: Boolean) {
        check(V386DriveReleaseGate.CERTIFIED && ownerExplicitlyActivated && verifiedAuthorization)
        val app = context.applicationContext
        val store = V384DriveBackupState(app)
        check(store.identity() == expected && store.read(expected).draft == cadence)
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
        check(V385DrivePassphraseVault(app).isReady(expected))
        val hours = requireNotNull(cadence.intervalHours)
        val request = PeriodicWorkRequestBuilder<V386EncryptedDriveWorker>(hours, TimeUnit.HOURS)
            .setInitialDelay(hours, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true).build())
            .setInputData(workDataOf("account" to expected.userId, "generation" to expected.generation,
                "cadence" to cadence.name))
            .build()
        WorkManager.getInstance(app).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK)
    }
}
