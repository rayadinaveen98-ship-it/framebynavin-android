package com.framebynavin.app.cloud

import android.content.Context
import com.framebynavin.app.data.V341UnifiedBackupManager
import com.framebynavin.app.data.V341UnifiedBackupPreview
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
            val account = CloudLocalStore(app)
            suspend fun requireCurrent() {
                check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
                check(account.generation() == expectedGeneration)
                check(account.loadSession()?.userId == expectedUserId)
                transport.requireCurrentAccount(expectedUserId)
                check(account.generation() == expectedGeneration)
                check(account.loadSession()?.userId == expectedUserId)
                currentCoroutineContext().ensureActive()
            }
            requireCurrent()
            val staging = Files.createTempDirectory(app.cacheDir.toPath(), "backlot-unified-export-").toFile()
            try {
                val file = File(staging, "encrypted.backlot")
                file.outputStream().buffered().use { manager.export(passphrase, it) }
                val size = file.length()
                require(size in 1..MAX_ENCRYPTED_BYTES)
                file.inputStream().buffered().use { manager.verify(passphrase, it) }
                val expected = file.inputStream().buffered().use { digestExact(it, size) }
                requireCurrent()
                val fileId = transport.createEncryptedCopy("backlot-encrypted-v1-${UUID.randomUUID()}.backlot", file)
                require(fileId.matches(Regex("[A-Za-z0-9_-]{1,256}")))
                requireCurrent()
                var verified: V341UnifiedBackupPreview? = null
                // Download to private staging with strict size and streaming digest checks.
                val downloaded = File(staging, "downloaded.backlot")
                transport.downloadEncryptedCopy(fileId) { input ->
                    check(verified == null) { "Duplicate download callback" }
                    val actual = downloaded.outputStream().buffered().use { output ->
                        val digest = MessageDigest.getInstance("SHA-256")
                        val buffer = ByteArray(64 * 1024)
                        var count = 0L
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
                        digest.digest()
                    }
                    check(MessageDigest.isEqual(expected, actual)) { "Drive copy integrity mismatch" }
                    verified = downloaded.inputStream().buffered().use { manager.verify(passphrase, it) }
                }
                requireCurrent()
                V383VerifiedDriveReceipt(
                    expectedUserId, expectedGeneration, fileId, System.currentTimeMillis(), size,
                    expected.joinToString("") { "%02x".format(it.toInt() and 0xff) },
                    requireNotNull(verified),
                )
            } finally {
                staging.deleteRecursively()
            }
        }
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
