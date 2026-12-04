package com.framebynavin.app.data

import android.content.Context
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Read-only historical voice provenance. A completed transaction's retained
 * receipt and archive checksums are not sufficient by themselves: decrypt
 * both exact historical archives with their own owner-supplied passphrase.
 * This class neither persists credentials nor grants restore authority.
 * Integration into reservation/restart/finalization is a separate gate.
 */
internal class V394HistoricalVoiceProvenance(context: Context) {
    private val app = context.applicationContext
    private val verified = V378UnifiedVerifiedEvidenceJournal(app)
    private val release = V379UnifiedReleaseJournal(app)

    internal suspend fun authenticate(
        transactionId: String,
        historicalPassphrase: CharArray,
        ownerConfirmed: Boolean,
    ): Set<V366VoiceBytes> = withContext(Dispatchers.IO) {
        require(ownerConfirmed && historicalPassphrase.size >= 12)
        require(UUID.fromString(transactionId).toString() == transactionId)
        val history = File(app.filesDir, "backlot-unified-retained-recovery-history-v1")
        val directory = File(history, transactionId)
        requireOwnedDirectory(history, app.filesDir)
        requireOwnedDirectory(directory, history)
        val proof = requireNotNull(verified.inspectRetained(transactionId))
        val terminal = requireNotNull(release.inspectRetained(transactionId))
        check(terminal.step == V379ReleaseStep.ALARMS_RECONCILED &&
            terminal.transactionId == transactionId && proof.transactionId == transactionId &&
            proof.outcome == terminal.outcome &&
            proof.checkpointSha256 == terminal.checkpointSha256 &&
            V379UnifiedReleaseJournal.proofDigest(proof) == terminal.verificationSha256)
        val checkpointFile = ownedFile(directory, V344UnifiedRestoreJournal.ROOT_NAME,
            "active.journal", 8192L)
        val choiceFile = ownedFile(directory, "backlot-unified-owner-recovery-decision-v1",
            "owner-choice.json", 4096L)
        val checkpoint = V344UnifiedRestoreCheckpointCodec.decode(checkpointFile.readBytes())
        val choice = V347OwnerRecoveryDecisionCodec.decode(choiceFile.readBytes())
        check(checkpoint.transactionId == transactionId &&
            V379UnifiedReleaseJournal.sha256(
                V344UnifiedRestoreCheckpointCodec.encode(checkpoint)) == terminal.checkpointSha256 &&
            choice.transactionId == transactionId &&
            V379UnifiedReleaseJournal.sha256(
                V347OwnerRecoveryDecisionCodec.encode(choice)) == proof.ownerDirectionSha256)
        val original = ownedFile(directory, "backlot-unified-owner-recovery-escrow-v1",
            "original-owner-encrypted-unified.zip", MAX_ARCHIVE_BYTES)
        val selected = ownedFile(directory, "backlot-unified-owner-restore-preparation-v1",
            "incoming-unified-encrypted.zip", MAX_ARCHIVE_BYTES)
        val hashes = authenticateVoice(original, checkpoint.escrowSha256, historicalPassphrase) +
            authenticateVoice(selected, checkpoint.sourceSha256, historicalPassphrase)
        // Reject drift in historical receipt, checkpoint, direction or archive
        // during the read. Never remove, repair or rename any evidence.
        check(verified.inspectRetained(transactionId) == proof &&
            release.inspectRetained(transactionId) == terminal &&
            V344UnifiedRestoreCheckpointCodec.decode(ownedFile(directory,
                V344UnifiedRestoreJournal.ROOT_NAME, "active.journal", 8192L).readBytes()) == checkpoint &&
            V347OwnerRecoveryDecisionCodec.decode(ownedFile(directory,
                "backlot-unified-owner-recovery-decision-v1", "owner-choice.json", 4096L).readBytes()) == choice &&
            sha(ownedFile(directory, "backlot-unified-owner-recovery-escrow-v1",
                original.name, MAX_ARCHIVE_BYTES)) == checkpoint.escrowSha256 &&
            sha(ownedFile(directory, "backlot-unified-owner-restore-preparation-v1",
                selected.name, MAX_ARCHIVE_BYTES)) == checkpoint.sourceSha256)
        hashes
    }

    private fun authenticateVoice(
        archive: File, expectedSha: String, passphrase: CharArray,
    ): Set<V366VoiceBytes> {
        check(sha(archive) == expectedSha) { "Historical encrypted archive changed" }
        return archive.inputStream().buffered().use { input ->
            V341UnifiedOwnerArchive.stageAndVerify(input, passphrase, app.cacheDir).use { pair ->
                val staged = pair.creator.inputStream().buffered().use {
                    PortableBackupArchive.stage(it, app.cacheDir)
                }
                try {
                    check(staged.isArchive)
                    check(staged.mediaByIdeaId.size <= 10_000)
                    staged.mediaByIdeaId.values.map { file ->
                        check(Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS) &&
                            !Files.isSymbolicLink(file.toPath()) &&
                            file.length() in 1L..(512L * 1024L * 1024L))
                        V366VoiceBytes(file.length(), sha(file))
                    }.toSet()
                } finally { staged.cleanup() }
            }
        }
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
            file.canonicalFile.parentFile == root.canonicalFile && file.length() in 1L..max)
        return file
    }

    private fun sha(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (n > 0) digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }

    companion object {
        private const val MAX_ARCHIVE_BYTES = 3L * 1024L * 1024L * 1024L
    }
}
