package com.framebynavin.app.cloud

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/** Local metadata only; never stores OAuth tokens, passphrases or archive content. */
internal class V384DriveBackupState(context: Context) {
    private val app = context.applicationContext
    private val account = CloudLocalStore(app)
    private val root = File(app.noBackupFilesDir, "encrypted-drive-state-v1")

    internal data class Identity(val userId: String, val generation: Long)
    internal data class Receipt(
        val fileId: String,
        val verifiedAtMillis: Long,
        val encryptedBytes: Long,
        val encryptedSha256: String,
    )

    internal data class Snapshot(
        val draft: V383DriveCadence = V383DriveCadence.OFF,
        val receipts: List<Receipt> = emptyList(),
    )

    fun identity(): Identity? {
        val generation = account.generation()
        val session = account.loadSession() ?: return null
        if (account.generation() != generation) return null
        return Identity(session.userId, generation)
    }

    /** A new login generation never inherits a previous schedule draft. */
    fun read(expected: Identity): Snapshot = synchronized(lock) {
        requireCurrent(expected)
        val stored = readState(expected.userId)
        val result = Snapshot(
            draft = if (stored.first == expected.generation) stored.second.draft else V383DriveCadence.OFF,
            receipts = stored.second.receipts,
        )
        requireCurrent(expected)
        result
    }

    /** Saves a preference ONLY. No worker, authorization, or consent is activated. */
    fun saveDraft(expected: Identity, cadence: V383DriveCadence) = synchronized(lock) {
        requireCurrent(expected)
        val previous = readState(expected.userId).second
        if (previous.draft != cadence || cadence == V383DriveCadence.OFF) {
            V386EncryptedDriveScheduler.cancel(app)
        }
        val next = previous.copy(draft = cadence)
        writeState(expected, next)
        check(read(expected) == next) { "Backup preference readback failed" }
    }

    /** Future verified transport caller only. Not currently wired to an upload. */
    fun recordVerified(expected: Identity, verified: V383VerifiedDriveReceipt) = synchronized(lock) {
        requireCurrent(expected)
        require(verified.accountUserId == expected.userId && verified.accountGeneration == expected.generation)
        val receipt = validate(Receipt(
            verified.fileId, verified.verifiedAtMillis, verified.encryptedBytes, verified.encryptedSha256,
        ))
        val previous = read(expected)
        val history = (listOf(receipt) + previous.receipts.filterNot { it.fileId == receipt.fileId })
            .sortedByDescending { it.verifiedAtMillis }.take(MAX_HISTORY)
        val next = previous.copy(receipts = history)
        writeState(expected, next)
        check(read(expected) == next) { "Backup receipt readback failed" }
    }

    /** Removes local metadata only after the caller has proven explicit remote deletion. */
    fun forgetConfirmedDeletion(expected: Identity, receipt: Receipt) = synchronized(lock) {
        val previous = read(expected)
        check(receipt in previous.receipts) { "Verified backup selection changed" }
        val next = previous.copy(receipts = previous.receipts.filterNot { it == receipt })
        writeState(expected, next)
        check(read(expected) == next) { "Deleted backup receipt could not be reconciled" }
    }

    private fun requireCurrent(expected: Identity) {
        check(identity() == expected) { "Account changed; backup state unavailable." }
    }

    private fun file(userId: String): AtomicFile {
        require(userId.isNotBlank())
        val digest = MessageDigest.getInstance("SHA-256").digest(userId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return AtomicFile(File(root, "$digest.json"))
    }

    private fun readState(userId: String): Pair<Long, Snapshot> {
        val atomic = file(userId)
        val raw = try {
            atomic.openRead().use {
                val bytes = it.readNBytesCompat(MAX_STATE_BYTES + 1)
                check(bytes.size <= MAX_STATE_BYTES)
                String(bytes, Charsets.UTF_8)
            }
        } catch (missing: java.io.FileNotFoundException) {
            if (atomic.baseFile.exists() || File(atomic.baseFile.path + ".bak").exists() ||
                File(atomic.baseFile.path + ".new").exists()) throw missing
            return -1L to Snapshot()
        }
        val json = JSONObject(raw)
        require(json.getInt("version") == 1)
        val generation = json.getLong("generation")
        val cadence = V383DriveCadence.valueOf(json.getString("draft"))
        val history = json.getJSONArray("receipts")
        require(history.length() <= MAX_HISTORY)
        val receipts = List(history.length()) { index ->
            val item = history.getJSONObject(index)
            validate(Receipt(item.getString("id"), item.getLong("at"), item.getLong("bytes"), item.getString("sha256")))
        }
        require(receipts.map { it.fileId }.distinct().size == receipts.size)
        return generation to Snapshot(cadence, receipts.sortedByDescending { it.verifiedAtMillis })
    }

    private fun writeState(expected: Identity, snapshot: Snapshot) {
        requireCurrent(expected)
        check(root.isDirectory || root.mkdirs())
        val history = JSONArray()
        snapshot.receipts.forEach {
            history.put(JSONObject().put("id", it.fileId).put("at", it.verifiedAtMillis)
                .put("bytes", it.encryptedBytes).put("sha256", it.encryptedSha256))
        }
        val bytes = JSONObject().put("version", 1).put("generation", expected.generation)
            .put("draft", snapshot.draft.name).put("receipts", history).toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_STATE_BYTES)
        val atomic = file(expected.userId)
        var stream: FileOutputStream? = null
        try {
            stream = atomic.startWrite()
            stream.write(bytes)
            stream.fd.sync()
            requireCurrent(expected)
            atomic.finishWrite(stream)
            stream = null
        } finally { stream?.let(atomic::failWrite) }
    }

    private fun validate(receipt: Receipt): Receipt {
        require(receipt.fileId.matches(Regex("[A-Za-z0-9_-]{1,256}")))
        require(receipt.verifiedAtMillis > 0 && receipt.encryptedBytes in 1..V383EncryptedDriveTransfer.MAX_ENCRYPTED_BYTES)
        require(receipt.encryptedSha256.matches(Regex("[a-f0-9]{64}")))
        return receipt
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (out.size() < limit) {
            val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    companion object {
        private val lock = Any()
        private const val MAX_HISTORY = 30
        private const val MAX_STATE_BYTES = 32_768
    }
}
