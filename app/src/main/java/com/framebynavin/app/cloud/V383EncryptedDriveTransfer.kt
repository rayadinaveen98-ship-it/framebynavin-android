package com.framebynavin.app.cloud

import android.content.Context
import com.framebynavin.app.data.V341UnifiedBackupManager
import com.framebynavin.app.data.V341UnifiedBackupPreview
import com.framebynavin.app.data.V341UnifiedRestoreInspection
import com.framebynavin.app.data.V382RecoveryEvidenceGuard
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * An adapter must independently prove BOTH Google Drive identity and the current
 * Backlot account generation. No production adapter or worker is wired yet.
 * Implementations must stream only within the authorized app-private Drive
 * namespace, use create-only semantics, and never silently retry a create.
 */
internal interface V383AccountBoundDriveTransport {
    suspend fun requireCurrentAccount(expectedUserId: String)
    suspend fun createEncryptedCopy(name: String, source: File): String
    suspend fun downloadEncryptedCopy(fileId: String, consume: suspend (InputStream) -> Unit)
}

internal data class V383VerifiedDriveReceipt(
    val accountUserId: String,
    val accountGeneration: Long,
    val fileId: String,
    val verifiedAtMillis: Long,
    val encryptedBytes: Long,
    val encryptedSha256: String,
    val preview: V341UnifiedBackupPreview,
)

/** Staged transfer coordinator. No scheduling, credentials, or restore writes. */
internal class V383EncryptedDriveTransfer(context: Context) {
    private val app = context.applicationContext
    private val manager = V341UnifiedBackupManager(app)

    suspend fun createVerifiedCopy(
        expectedUserId: String,
        expectedGeneration: Long,
        passphrase: CharArray,
        transport: V383AccountBoundDriveTransport,
    ): V383VerifiedDriveReceipt = gate.withLock {
        withContext(Dispatchers.IO) {
            require(expectedUserId.isNotBlank() && expectedGeneration >= 0 && passphrase.size >= 12)
            requireCurrent(expectedUserId, expectedGeneration, transport)
            val staging = Files.createTempDirectory(app.cacheDir.toPath(), "backlot-unified-export-").toFile()
            try {
                val file = File(staging, "encrypted.backlot")
                file.outputStream().buffered().use { manager.export(passphrase, it) }
                val size = file.length()
                require(size in 1..MAX_ENCRYPTED_BYTES)
                file.inputStream().buffered().use { manager.verify(passphrase, it) }
                val expected = file.inputStream().buffered().use { digestExact(it, size) }
                requireCurrent(expectedUserId, expectedGeneration, transport)
                val fileId = transport.createEncryptedCopy("backlot-encrypted-v1-${UUID.randomUUID()}.backlot", file)
                requireValidFileId(fileId)
                requireCurrent(expectedUserId, expectedGeneration, transport)
                val downloaded = File(staging, "downloaded.backlot")
                downloadExact(transport, fileId, downloaded, size, expected)
                requireCurrent(expectedUserId, expectedGeneration, transport)
                val verified = downloaded.inputStream().buffered().use { manager.verify(passphrase, it) }
                requireCurrent(expectedUserId, expectedGeneration, transport)
                V383VerifiedDriveReceipt(
                    expectedUserId, expectedGeneration, fileId, System.currentTimeMillis(), size,
                    expected.joinToString("") { "%02x".format(it.toInt() and 0xff) },
                    verified,
                )
            } finally {
                staging.deleteRecursively()
            }
        }
    }

    /**
     * Authenticate a selected locally recorded receipt and pass the exact archive
     * through the existing read-only restore inspection. No restore is executed,
     * permissions are not requested, and no remote file is changed.
     */
    suspend fun inspectVerifiedCopy(
        expected: V384DriveBackupState.Identity,
        receipt: V384DriveBackupState.Receipt,
        passphrase: CharArray,
        transport: V383AccountBoundDriveTransport,
    ): V341UnifiedRestoreInspection = gate.withLock {
        withContext(Dispatchers.IO) {
            require(passphrase.size >= 12)
            requireValidFileId(receipt.fileId)
            require(receipt.encryptedBytes in 1..MAX_ENCRYPTED_BYTES)
            require(receipt.encryptedSha256.matches(Regex("[a-f0-9]{64}")))
            val state = V384DriveBackupState(app)
            suspend fun requireSelectionCurrent() {
                requireCurrent(expected.userId, expected.generation, transport)
                check(receipt in state.read(expected).receipts) { "Verified backup selection changed" }
            }
            // Reject an unavailable selection before opening any Drive connection.
            check(receipt in state.read(expected).receipts) { "Verified backup selection changed" }
            requireSelectionCurrent()
            val digest = receipt.encryptedSha256.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            val staging = Files.createTempDirectory(app.cacheDir.toPath(), "backlot-unified-export-").toFile()
            try {
                val downloaded = File(staging, "downloaded.backlot")
                downloadExact(transport, receipt.fileId, downloaded, receipt.encryptedBytes, digest)
                requireSelectionCurrent()
                val inspection = downloaded.inputStream().buffered().use { manager.inspectRestore(passphrase, it) }
                requireSelectionCurrent()
                inspection
            } finally {
                staging.deleteRecursively()
            }
        }
    }

    private fun requireValidFileId(fileId: String) {
        require(fileId.matches(Regex("[A-Za-z0-9_-]{1,256}")))
    }

    private suspend fun requireCurrent(
        userId: String,
        generation: Long,
        transport: V383AccountBoundDriveTransport,
    ) {
        val state = V384DriveBackupState(app)
        val expected = V384DriveBackupState.Identity(userId, generation)
        fun checkLocal() {
            check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
            check(state.identity() == expected)
        }
        checkLocal()
        transport.requireCurrentAccount(userId)
        checkLocal()
        currentCoroutineContext().ensureActive()
    }

    private suspend fun downloadExact(
        transport: V383AccountBoundDriveTransport,
        fileId: String,
        destination: File,
        size: Long,
        expected: ByteArray,
    ) {
        var complete = false
        transport.downloadEncryptedCopy(fileId) { input ->
            check(!complete && !destination.exists()) { "Duplicate download callback" }
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            var count = 0L
            destination.outputStream().buffered().use { output ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    count += n
                    check(count <= size) { "Downloaded copy is oversized" }
                    output.write(buffer, 0, n)
                    digest.update(buffer, 0, n)
                }
                check(count == size) { "Downloaded copy is truncated" }
            }
            check(MessageDigest.isEqual(expected, digest.digest())) { "Drive copy integrity mismatch" }
            complete = true
        }
        check(complete) { "Drive copy was not downloaded" }
    }

    private suspend fun digestExact(input: InputStream, size: Long): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var count = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val n = input.read(buffer)
            if (n < 0) break
            count += n
            check(count <= size)
            digest.update(buffer, 0, n)
        }
        check(count == size)
        return digest.digest()
    }

    companion object {
        private val gate = Mutex()
        internal const val MAX_ENCRYPTED_BYTES = 2_600_000_000L
    }
}
