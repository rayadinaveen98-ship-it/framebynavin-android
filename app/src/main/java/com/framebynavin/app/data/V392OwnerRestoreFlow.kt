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

    internal enum class RecoveryDirection { CONTINUE_SELECTED, RESTORE_ORIGINAL }

    /**
     * Resume only an explicitly reviewed, exact durable checkpoint. Never
     * restart a partially written restore via executeReserved. The native
     * engines still authenticate all archives and enforce their own fences.
     * Unknown/torn stages remain blocked rather than guessing a repair.
     */
    internal suspend fun recoverInterrupted(
        expected: V344UnifiedRestoreCheckpoint,
        password: CharArray,
        direction: RecoveryDirection,
        ownerApproved: Boolean,
        forwardConsent: Consent? = null,
    ): V377UnifiedFinalReadOnlyProof = gate.withLock {
        withContext(Dispatchers.IO) {
            require(ownerApproved && password.size >= 12)
            if (direction == RecoveryDirection.CONTINUE_SELECTED) {
                require(forwardConsent?.complete == true)
            }
            check(journal.requireCheckpointReadOnly() == expected)
            check(!V379UnifiedReleaseJournal(app).hasEvidence()) {
                "Resume the already-started finalization instead"
            }
            val existingProof = V378UnifiedVerifiedEvidenceJournal(app).inspect()
            if (existingProof != null) {
                check(existingProof.transactionId == expected.transactionId &&
                    existingProof.outcome == if (direction == RecoveryDirection.CONTINUE_SELECTED)
                        V377VerifiedOwnerOutcome.SELECTED_TARGET_RESTORED
                    else V377VerifiedOwnerOutcome.ORIGINAL_RESTORED)
                val verified = V377UnifiedFinalVerification(app).inspectOwnerApproved(true, password)
                check(verified == existingProof)
                return@withContext verified
            }
            val proof = V346UnifiedInterruptedRecoveryReview(app).inspect(true, password)
            check(proof.journal == expected)
            val choices = V347OwnerRecoveryDecisionJournal(app)
            if (direction == RecoveryDirection.CONTINUE_SELECTED) {
                when (expected.step) {
                    V344UnifiedRestoreStep.CREATOR_WRITTEN -> {
                        V358UnifiedPersonalForwardStage(app).executeInternalOnly(password, true, true)
                    }
                    V344UnifiedRestoreStep.BEFORE_PERSONAL -> {
                        when (V360UnifiedPersonalV2RecoveryInspector(app).inspectReadOnly()) {
                            is V360UnifiedPersonalV2RecoveryInspector.Assessment.NativeV2Active ->
                                V362UnifiedActivePersonalResume(app).ownerApproveInternalOnly(password, true)
                            is V360UnifiedPersonalV2RecoveryInspector.Assessment.NativeV2CompletedAndArchived ->
                                V361UnifiedPersonalCompletedHandoff(app).ownerApproveCheckpointOnly(password, true)
                            else -> error("Personal recovery needs separately authenticated repair")
                        }
                    }
                    V344UnifiedRestoreStep.PERSONAL_WRITTEN,
                    V344UnifiedRestoreStep.VERIFYING_BOTH,
                    V344UnifiedRestoreStep.BOTH_VERIFIED -> Unit
                    else -> error("This checkpoint cannot resume the selected restore through this route")
                }
                V381UnifiedVerifiedForwardCompletion(app).verifyForwardAndRecordInternalOnly(true, password)
            } else {
                check(expected.step != V344UnifiedRestoreStep.PREPARED_NO_WRITES) {
                    "Use the separate unwritten cancellation path"
                }
                if (expected.step == V344UnifiedRestoreStep.BEFORE_CREATOR) {
                    val native = V364UnifiedCreatorPendingRecoveryProof(app).inspectReadOnly()
                    check(native is V364UnifiedCreatorPendingRecoveryProof.Assessment.BoundOriginal ||
                        native is V364UnifiedCreatorPendingRecoveryProof.Assessment.VoiceAllocatedBeforeNativeCreatorJournal) {
                        "Creator original recovery evidence needs separate review"
                    }
                }
                when (val existing = choices.readOnlyStatus()) {
                    V347OwnerRecoveryDecisionJournal.ReadState.None ->
                        choices.recordChoice(proof, V347OwnerRecoveryChoice.REQUEST_REVERSE_ORIGINAL, true)
                    is V347OwnerRecoveryDecisionJournal.ReadState.Recorded ->
                        check(existing.choice.choice == V347OwnerRecoveryChoice.REQUEST_REVERSE_ORIGINAL)
                    else -> error("Existing recovery direction cannot be changed")
                }
                val creator = V368UnifiedCreatorNativeReverseStage(app)
                when (expected.step) {
                    V344UnifiedRestoreStep.BEFORE_CREATOR ->
                        creator.restoreBothOriginalBeforePersonalWritesInternalOnly(true, password)
                    V344UnifiedRestoreStep.CREATOR_WRITTEN ->
                        creator.restoreBothOriginalFromCommittedCreatorInternalOnly(true, password)
                    V344UnifiedRestoreStep.BEFORE_PERSONAL,
                    V344UnifiedRestoreStep.PERSONAL_WRITTEN,
                    V344UnifiedRestoreStep.VERIFYING_BOTH,
                    V344UnifiedRestoreStep.BOTH_VERIFIED -> {
                        val noHandoff = expected.step == V344UnifiedRestoreStep.BEFORE_PERSONAL &&
                            V360UnifiedPersonalV2RecoveryInspector(app).inspectReadOnly() ==
                                V360UnifiedPersonalV2RecoveryInspector.Assessment.NoHandoff
                        if (!noHandoff) {
                            V375UnifiedPersonalOriginalRollbackExecutor(app)
                                .restorePersonalOriginalInternalOnly(true, password)
                        }
                        creator.restoreBothOriginalFromCommittedCreatorInternalOnly(true, password)
                    }
                    else -> error("Unsupported original recovery checkpoint")
                }
                V377UnifiedFinalVerification(app).recordVerifiedOwnerOutcomeInternalOnly(true, password)
            }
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

    /** Owner-confirmed cancellation of the exact unwritten checkpoint only.
     * Retain the encrypted source and original until a separate discard action.
     */
    internal suspend fun cancelUnwritten(
        expected: V344UnifiedRestoreCheckpoint,
        password: CharArray,
        ownerConfirmed: Boolean,
    ): V348PrewriteAbortReceipt = gate.withLock {
        withContext(Dispatchers.IO) {
            require(ownerConfirmed && expected.step == V344UnifiedRestoreStep.PREPARED_NO_WRITES)
            requireFreshReceiptSlots()
            check(journal.requireCheckpointReadOnly() == expected)
            V348UnifiedPrewriteAbort(app).abortOwnerApproved(password, true)
        }
    }

    /** Explicitly discard only staged copies with no active combined or
     * native recovery. Never use this to clear an interrupted live restore.
     */
    internal suspend fun discardUnwrittenCopies(ownerConfirmed: Boolean) = gate.withLock {
        withContext(Dispatchers.IO) {
            require(ownerConfirmed)
            check(!V344UnifiedRestoreJournal.hasPendingFor(app) &&
                !V347OwnerRecoveryDecisionJournal.hasPendingFor(app) &&
                !V378UnifiedVerifiedEvidenceJournal(app).hasEvidence() &&
                !V379UnifiedReleaseJournal(app).hasEvidence() &&
                !IdeaProjectConversion(app).hasPendingRecovery())
            val root = app.filesDir
            val native = java.io.File(root, "creator_restore_recovery_v181")
            check(java.nio.file.Files.notExists(native.toPath(),
                java.nio.file.LinkOption.NOFOLLOW_LINKS) || (native.isDirectory &&
                !java.nio.file.Files.isSymbolicLink(native.toPath()) &&
                listOf("pending.json", "pending.json.new", "pending.json.bak").none {
                    !java.nio.file.Files.notExists(java.io.File(native, it).toPath(),
                        java.nio.file.LinkOption.NOFOLLOW_LINKS)
                }))
            val personal = com.framebynavin.app.personal.StabilizationPersonalMutationGate.journalRootFor(app)
            val personalV2 = com.framebynavin.app.personal.Phase1V2RecoveryRoots.alongsideLegacy(personal)
            check(listOf(personal, personalV2).all {
                java.nio.file.Files.notExists(it.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)
            })
            // Escrow first; never orphan an active escrow from its source.
            escrow.discard(true)
            source.discard(true)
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
