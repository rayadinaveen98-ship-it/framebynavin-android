package com.framebynavin.app.data

import android.content.Context
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.security.MessageDigest

/**
 * Retire only terminal receipt pairs, never live owner data. The verified
 * receipt moves first, release receipt last. A death between the two moves
 * is resumed using the still-active terminal release receipt as the exact
 * transaction locator. No old passphrase or live-record equality required:
 * the owner may legitimately have edited records after completion.
 *
 * The caller serializes new restore preparation and this retirement.
 * The alarm worker cannot advance a terminal release receipt further.
 */
internal class V393CompletedRestoreRetention(context: Context) {
    private val app = context.applicationContext
    private val verified = V378UnifiedVerifiedEvidenceJournal(app)
    private val release = V379UnifiedReleaseJournal(app)

    fun retainCompleted(): String? {
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app)) {
            "Active recovery must finish before prior receipts can be retained"
        }
        val state = release.inspect()
        if (state == null) {
            check(!verified.hasEvidence()) { "Unpaired active verification receipt" }
            return null
        }
        check(state.step == V379ReleaseStep.ALARMS_RECONCILED) {
            "Previous restore finalization or reminder reconciliation has not finished"
        }
        val id = state.transactionId
        val history = File(app.filesDir, "backlot-unified-retained-recovery-history-v1")
        val directory = File(history, id)
        requireOwnedDirectory(history, app.filesDir)
        requireOwnedDirectory(directory, history)
        val activeProof = verified.inspect()
        val retainedProof = verified.inspectRetained(id)
        check((activeProof == null) != (retainedProof == null)) {
            "Missing or duplicate completed verification receipt"
        }
        val proof = activeProof ?: requireNotNull(retainedProof)
        check(proof.transactionId == id && proof.outcome == state.outcome &&
            proof.checkpointSha256 == state.checkpointSha256 &&
            V379UnifiedReleaseJournal.proofDigest(proof) == state.verificationSha256 &&
            release.inspectRetained(id) == null) {
            "Completed receipts do not bind exactly one owner transaction"
        }
        val checkpoint = V344UnifiedRestoreCheckpointCodec.decode(
            ownedFile(directory, V344UnifiedRestoreJournal.ROOT_NAME, "active.journal", 8192L)
                .readBytes(),
        )
        check(checkpoint.transactionId == id &&
            V379UnifiedReleaseJournal.sha256(
                V344UnifiedRestoreCheckpointCodec.encode(checkpoint),
            ) == state.checkpointSha256)
        val choice = V347OwnerRecoveryDecisionCodec.decode(
            ownedFile(directory, "backlot-unified-owner-recovery-decision-v1",
                "owner-choice.json", 4096L).readBytes(),
        )
        check(choice.transactionId == id &&
            V379UnifiedReleaseJournal.sha256(
                V347OwnerRecoveryDecisionCodec.encode(choice),
            ) == proof.ownerDirectionSha256)
        // Verify historical encrypted bytes against the original durable
        // checkpoint. Do not decrypt using a new backup's different password.
        check(sha(ownedFile(directory, "backlot-unified-owner-recovery-escrow-v1",
            "original-owner-encrypted-unified.zip", MAX_ARCHIVE_BYTES)) == checkpoint.escrowSha256)
        check(sha(ownedFile(directory, "backlot-unified-owner-restore-preparation-v1",
            "incoming-unified-encrypted.zip", MAX_ARCHIVE_BYTES)) == checkpoint.sourceSha256)
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app) &&
            release.inspect() == state && verified.inspect() == activeProof &&
            verified.inspectRetained(id) == retainedProof)
        V379AtomicOwnerHistory.retain(app, id, "backlot-unified-verified-outcome-v1", true)
        check(!verified.hasEvidence() && verified.inspectRetained(id) == proof)
        V379AtomicOwnerHistory.retain(app, id, "backlot-unified-final-release-v1", true)
        check(!release.hasEvidence() && release.inspectRetained(id) == state)
        return id
    }

    private fun requireOwnedDirectory(directory: File, parent: File) {
        check(directory.isDirectory && !Files.isSymbolicLink(directory.toPath()) &&
            directory.canonicalFile.parentFile == parent.canonicalFile)
    }

    private fun ownedFile(parent: File, folder: String, name: String, max: Long): File {
        val root = File(parent, folder)
        requireOwnedDirectory(root, parent)
        val file = File(root, name)
        check(Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS) &&
            !Files.isSymbolicLink(file.toPath()) &&
            file.canonicalFile.parentFile == root.canonicalFile &&
            file.length() in 1L..max)
        return file
    }

    private fun sha(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }

    companion object {
        private const val MAX_ARCHIVE_BYTES = 3L * 1024L * 1024L * 1024L
    }
}
