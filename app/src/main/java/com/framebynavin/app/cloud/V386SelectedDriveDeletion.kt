package com.framebynavin.app.cloud

import android.content.Context
import com.framebynavin.app.data.V382RecoveryEvidenceGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * A future real adapter must bind BOTH accounts, verify private file metadata again at
 * deletion, and return true only for a definitive provider success. No real adapter
 * or UI is wired, and implementations must not retry an uncertain deletion.
 */
internal interface V386SelectedDriveDeleteTransport {
    suspend fun requireCurrentAccount(expectedUserId: String)
    suspend fun deleteExactPrivateCopy(selection: V383DriveInventoryEntry): Boolean
}

internal data class V386SelectedDriveDeleteReview(
    val identity: V384DriveBackupState.Identity,
    val verifiedReceipt: V384DriveBackupState.Receipt,
    val remoteSelection: V383DriveInventoryEntry,
)

/** Coordinates one explicitly confirmed backup; never accepts an inventory entry alone. */
internal class V386SelectedDriveDeletion(context: Context) {
    private val app = context.applicationContext

    suspend fun delete(
        review: V386SelectedDriveDeleteReview,
        permanentlyDeleteThisExactCopyConfirmed: Boolean,
        transport: V386SelectedDriveDeleteTransport,
    ): Boolean = gate.withLock {
        withContext(Dispatchers.IO) {
            check(permanentlyDeleteThisExactCopyConfirmed) { "Confirm permanent deletion of the selected backup" }
            val state = V384DriveBackupState(app)
            val identity = review.identity
            val receipt = review.verifiedReceipt
            val target = review.remoteSelection
            check(target.fileId == receipt.fileId && target.encryptedBytes == receipt.encryptedBytes)
            fun requireCurrentSelection() {
                check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
                check(receipt in state.read(identity).receipts) { "Verified backup selection changed" }
            }
            requireCurrentSelection()
            transport.requireCurrentAccount(identity.userId)
            currentCoroutineContext().ensureActive()
            requireCurrentSelection()
            if (!transport.deleteExactPrivateCopy(target)) return@withContext false
            // If identity changed or local write failed, keep the outcome unconfirmed
            // to the caller. The app must reconcile inventory, not replay the delete.
            transport.requireCurrentAccount(identity.userId)
            currentCoroutineContext().ensureActive()
            requireCurrentSelection()
            state.forgetConfirmedDeletion(identity, receipt)
            true
        }
    }

    companion object {
        private val gate = Mutex()
    }
}
