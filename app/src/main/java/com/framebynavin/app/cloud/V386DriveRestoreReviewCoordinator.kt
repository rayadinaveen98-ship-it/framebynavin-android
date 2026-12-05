package com.framebynavin.app.cloud

import android.content.Context
import com.framebynavin.app.data.V341UnifiedRestoreInspection
import com.framebynavin.app.data.V343UnifiedBaselineFingerprint
import com.framebynavin.app.data.V343UnifiedBaselineReader
import com.framebynavin.app.data.V382RecoveryEvidenceGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Read-only owner-review data, never a native restore authorization. */
internal data class V386DriveRestoreReview(
    val identity: V384DriveBackupState.Identity,
    val receipt: V384DriveBackupState.Receipt,
    val localBaseline: V343UnifiedBaselineFingerprint,
    val inspection: V341UnifiedRestoreInspection,
)

internal class V386DriveRestoreReviewCoordinator(context: Context) {
    private val app = context.applicationContext
    private val state = V384DriveBackupState(app)
    private val baseline = V343UnifiedBaselineReader(app)
    private val transfer = V383EncryptedDriveTransfer(app)

    suspend fun review(
        expected: V384DriveBackupState.Identity,
        selection: V384DriveBackupState.Receipt,
        passphrase: CharArray,
        ownerSelected: Boolean,
        transport: V383AccountBoundDriveTransport,
    ): V386DriveRestoreReview = withContext(Dispatchers.IO) {
        require(ownerSelected && passphrase.size >= 12) { "Select the exact encrypted backup and enter its passphrase" }
        requireReviewable(expected, selection)
        val before = baseline.capture()
        check(before.valid) { "This phone's current data needs review" }
        performReview(expected, selection, before, passphrase, transport)
    }

    /** Re-authenticates the exact copy and refuses a stale phone review, even without remote drift. */
    suspend fun recheck(
        reviewed: V386DriveRestoreReview,
        passphrase: CharArray,
        ownerConfirmedReview: Boolean,
        transport: V383AccountBoundDriveTransport,
    ): V386DriveRestoreReview = withContext(Dispatchers.IO) {
        require(ownerConfirmedReview && passphrase.size >= 12) { "Confirm review of the exact backup" }
        requireReviewable(reviewed.identity, reviewed.receipt)
        check(reviewed.localBaseline.valid && baseline.capture() == reviewed.localBaseline) {
            "This phone changed since the backup review"
        }
        performReview(reviewed.identity, reviewed.receipt, reviewed.localBaseline, passphrase, transport)
    }

    private suspend fun performReview(
        expected: V384DriveBackupState.Identity,
        selection: V384DriveBackupState.Receipt,
        before: V343UnifiedBaselineFingerprint,
        passphrase: CharArray,
        transport: V383AccountBoundDriveTransport,
    ): V386DriveRestoreReview {
        requireReviewable(expected, selection)
        val inspection = transfer.inspectVerifiedCopy(expected, selection, passphrase, transport)
        check(baseline.capture() == before) { "This phone changed during the backup review" }
        requireReviewable(expected, selection)
        // Existing native write fencing, rollback and separate exact approval
        // remain required. No staging input survives this read-only operation.
        return V386DriveRestoreReview(expected, selection, before, inspection)
    }

    private fun requireReviewable(expected: V384DriveBackupState.Identity, selection: V384DriveBackupState.Receipt) {
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
        check(selection in state.read(expected).receipts) { "Verified backup selection changed" }
    }
}
