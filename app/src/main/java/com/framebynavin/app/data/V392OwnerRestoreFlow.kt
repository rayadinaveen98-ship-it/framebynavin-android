package com.framebynavin.app.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * User-facing restore integration foundation. No direct store writes.
 * Existing engines retain authority over encrypted sources, owner choices,
 * domain locks, checkpoints and release. A UI must review an authenticated
 * prepared source before asking for explicit replacement/addition consent.
 *
 * NOT wired to a live restore button yet: repeat-restore receipt lifecycle,
 * interrupted-stage routing and screen acceptance must be certified first.
 */
internal class V392OwnerRestoreFlow(context: Context) {
    private val app = context.applicationContext
    private val source = V342UnifiedRestorePreparationStore(app)
    private val escrow = V343UnifiedRecoveryEscrow(app)
    private val journal = V344UnifiedRestoreJournal(app)

    internal data class Review(
        val source: V342UnifiedRestorePreparationStore.Status.ChecksumMatched,
        val inspection: V341UnifiedRestoreInspection,
    )

    internal data class Consent(
        val creatorReplacement: Boolean,
        val personalAdditions: Boolean,
        val externalMediaLimitations: Boolean,
        val preserveOriginalCopy: Boolean,
    ) {
        val complete: Boolean get() = creatorReplacement && personalAdditions &&
            externalMediaLimitations && preserveOriginalCopy
    }

    internal suspend fun prepareForReview(
        uri: Uri,
        password: CharArray,
        ownerSelected: Boolean,
    ): Review = gate.withLock {
        withContext(Dispatchers.IO) {
            require(ownerSelected && uri.scheme == "content" && password.size >= 12)
            check(!V382RecoveryEvidenceGuard.blocksNewOperations(app)) {
                "Existing recovery evidence must be reviewed first"
            }
            V393CompletedRestoreRetention(app).retainCompleted()
            requireFreshReceiptSlots()
            // Validate the actual file selected by the owner, then retain
            // the encrypted bytes. Never rely on the original provider URI
            // again for the write phase. Preparation itself is read-only
            // with respect to live Creator and Personal records.
            requireNotNull(app.contentResolver.openInputStream(uri)).buffered().use {
                source.prepare(it, password, ownerRequested = true)
            }
            reviewPreparedUnlocked(password)
        }
    }

    internal suspend fun reviewPrepared(password: CharArray): Review = gate.withLock {
        withContext(Dispatchers.IO) {
            check(!V344UnifiedRestoreJournal.hasPendingFor(app))
            requireFreshReceiptSlots()
            reviewPreparedUnlocked(password)
        }
    }

    private suspend fun reviewPreparedUnlocked(password: CharArray): Review {
        require(password.size >= 12)
        val retained = source.status() as? V342UnifiedRestorePreparationStore.Status.ChecksumMatched
            ?: error("Prepared source is missing or requires owner review")
        val inspected = source.inspectPrepared(password)
        check(source.status() == retained &&
            inspected.personalDiff.eligibleForOwnerReviewedAdditivePlanning) {
            "Prepared source changed or Personal data needs conflict review"
        }
        return Review(retained, inspected)
    }

    /** Deliberately stops at PREPARED_NO_WRITES; final user consent is separate. */
    internal suspend fun protectOriginalAndReserve(
        reviewedSource: V342UnifiedRestorePreparationStore.Status.ChecksumMatched,
        password: CharArray,
        consent: Consent,
    ): V344UnifiedRestoreCheckpoint = gate.withLock {
        withContext(Dispatchers.IO) {
            require(consent.complete && password.size >= 12) {
                "Explicit replacement, additions, limitations and original-copy approval required"
            }
            requireFreshReceiptSlots()
            check(!V344UnifiedRestoreJournal.hasPendingFor(app))
            check(reviewPreparedUnlocked(password).source == reviewedSource) {
                "The reviewed archive is no longer the prepared source"
            }
            when (escrow.status()) {
                V343UnifiedRecoveryEscrow.Status.None ->
                    escrow.retainOriginal(ownerConfirmed = true, passphrase = password)
                is V343UnifiedRecoveryEscrow.Status.BaselineRetained ->
                    escrow.inspectRetained(password)
                V343UnifiedRecoveryEscrow.Status.NeedsOwnerReview ->
                    error("Original recovery evidence needs owner review")
            }
            V349UnifiedRestoreReservation(app).reserveOnly(password, true)
            val reserved = journal.requireCheckpointReadOnly()
            check(reserved.step == V344UnifiedRestoreStep.PREPARED_NO_WRITES &&
                reserved.sourceId == reviewedSource.transactionId &&
                reserved.sourceSha256 == reviewedSource.sha256)
            reserved
        }
    }

    /**
     * First, uninterrupted write path only. If interrupted, never call this
     * again to restart the transaction. Owner recovery routes must use the
     * actual durable checkpoint and authenticate both retained archives.
     */
    internal suspend fun executeReserved(
        expected: V344UnifiedRestoreCheckpoint,
        password: CharArray,
        consent: Consent,
    ): V377UnifiedFinalReadOnlyProof = gate.withLock {
        withContext(Dispatchers.IO) {
            require(consent.complete && password.size >= 12)
            requireFreshReceiptSlots()
            check(expected.step == V344UnifiedRestoreStep.PREPARED_NO_WRITES &&
                journal.requireCheckpointReadOnly() == expected)
            val creator = V357UnifiedCreatorForwardStage(app).executeInternalOnly(true, password)
            check(creator.combinedTransactionId == expected.transactionId &&
                creator.checkpointReached == V344UnifiedRestoreStep.CREATOR_WRITTEN)
            val personal = V358UnifiedPersonalForwardStage(app).executeInternalOnly(password, true, true)
            check(personal.transactionId == expected.transactionId &&
                personal.checkpointReached == V344UnifiedRestoreStep.PERSONAL_WRITTEN)
            V381UnifiedVerifiedForwardCompletion(app)
                .verifyForwardAndRecordInternalOnly(true, password)
        }
    }

    internal suspend fun finalizeVerified(
        transactionId: String,
        password: CharArray,
        ownerApprovedFinalization: Boolean,
    ): V379UnifiedReleaseRecord = gate.withLock {
        withContext(Dispatchers.IO) {
            require(ownerApprovedFinalization && password.size >= 12)
            check(V378UnifiedVerifiedEvidenceJournal(app).inspect()?.transactionId == transactionId) {
                "Verified outcome is missing or belongs to a different restore"
            }
            V379UnifiedReleaseCoordinator(app).releaseOwnerVerifiedInternalOnly(true, password)
        }
    }

    /** Retry terminal receipt retirement only, without starting a new restore. */
    internal suspend fun retainCompletedHistory(ownerConfirmed: Boolean): String? = gate.withLock {
        withContext(Dispatchers.IO) {
            require(ownerConfirmed)
            V393CompletedRestoreRetention(app).retainCompleted()
        }
    }

    private fun requireFreshReceiptSlots() {
        check(!V378UnifiedVerifiedEvidenceJournal(app).hasEvidence() &&
            !V379UnifiedReleaseJournal(app).hasEvidence()) {
            "Previous restore receipts require verified history retention before a new restore"
        }
    }

    companion object {
        private val gate = Mutex()
    }
}
