package com.framebynavin.app.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** User-selected document only. Never deletes a provider document on failure. */
internal class V380VerifiedBackupExport(
    context: Context,
    // Instance-local instrumentation seam. Normal callers use the real
    // provider stream unchanged; never persisted or exposed through UI.
    private val wrapDestinationForTest: ((java.io.OutputStream) -> java.io.OutputStream)? = null,
) {
    private val app = context.applicationContext
    private val manager = V341UnifiedBackupManager(app)

    suspend fun save(uri: Uri, passphrase: CharArray): V341UnifiedBackupPreview =
        gate.withLock {
            withContext(Dispatchers.IO) {
                check(!V382RecoveryEvidenceGuard.blocksNewOperations(app)) { "Combined recovery evidence exists" }
                require(uri.scheme == "content")
                require(passphrase.size >= 12)
                val staging = Files.createTempDirectory(
                    app.cacheDir.toPath(), "backlot-unified-export-",
                ).toFile()
                try {
                    val file = File(staging, "owner-encrypted.backlot")
                    file.outputStream().buffered().use { manager.export(passphrase, it) }
                    val expected = file.inputStream().buffered().use { sha256(it) }
                    file.inputStream().buffered().use { manager.verify(passphrase, it) }
                    coroutineContext.ensureActive()
                    val destination = requireNotNull(app.contentResolver.openOutputStream(uri, "wt")) {
                        "Destination cannot be opened"
                    }
                    val sink = try {
                        wrapDestinationForTest?.invoke(destination) ?: destination
                    } catch (error: Throwable) {
                        runCatching { destination.close() }
                        throw error
                    }
                    sink.buffered().use { out ->
                        file.inputStream().buffered().use { input ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                out.write(buffer, 0, n)
                            }
                        }
                    }
                    coroutineContext.ensureActive()
                    val actual = requireNotNull(app.contentResolver.openInputStream(uri))
                        .buffered().use { sha256(it) }
                    check(MessageDigest.isEqual(expected, actual)) { "Saved document differs from export" }
                    val verified = requireNotNull(app.contentResolver.openInputStream(uri))
                        .buffered().use { manager.verify(passphrase, it) }
                    coroutineContext.ensureActive()
                    verified
                } finally {
                    staging.deleteRecursively()
                }
            }
        }

    private fun sha256(input: InputStream): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(bytes)
            if (n < 0) break
            digest.update(bytes, 0, n)
        }
        return digest.digest()
    }

    companion object {
        private val gate = Mutex()
    }
}
