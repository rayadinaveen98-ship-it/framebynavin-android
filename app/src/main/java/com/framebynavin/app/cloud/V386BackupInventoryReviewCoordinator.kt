package com.framebynavin.app.cloud

import android.content.Context
import com.framebynavin.app.data.V382RecoveryEvidenceGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Inspects provider metadata through already bound account proof. Not wired to a screen or worker. */
internal class V386BackupInventoryReviewCoordinator(context: Context) {
    private val app = context.applicationContext
    private val state = V384DriveBackupState(app)

    suspend fun review(
        expected: V384DriveBackupState.Identity,
        ownerRequestedInventory: Boolean,
        transport: V386DriveInventoryTransport,
    ): V386BackupInventoryReview = withContext(Dispatchers.IO) {
        require(ownerRequestedInventory) { "Open Drive backup history explicitly" }
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
        val receipts = state.read(expected).receipts
        val operation = currentCoroutineContext()
        V386BackupInventoryReviewEngine.scan(
            receipts.associate { it.fileId to it.encryptedBytes },
            requireCurrent = {
                operation.ensureActive()
                check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
                check(state.read(expected).receipts == receipts) { "Backup receipts changed during review" }
            },
            fetch = transport::listEncryptedCopies,
        )
    }
}
