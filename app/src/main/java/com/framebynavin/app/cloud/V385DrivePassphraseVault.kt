package com.framebynavin.app.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.framebynavin.app.data.V382RecoveryEvidenceGuard
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * One device-local enrollment, bound to a specific login generation.
 * No per-use authentication: explicit opt-in is required for future unattended
 * backup. Keystore protection is not a defense against compromised app code.
 * No credential is included in portable archives or Android auto-backup.
 */
internal class V385DrivePassphraseVault(context: Context) {
    private val app = context.applicationContext
    private val account = V384DriveBackupState(app)
    private val record = AtomicFile(File(app.noBackupFilesDir, "encrypted-drive-key-v1.bin"))

    fun enroll(expected: V384DriveBackupState.Identity, passphrase: CharArray, consent: Boolean) = synchronized(lock) {
        require(consent && passphrase.size in 12..256 && passphrase.any { !it.isWhitespace() })
        requireCurrent(expected)
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
        check(account.read(expected).draft != V383DriveCadence.OFF)
        // Do not overwrite an existing enrollment; the owner must forget it first.
        check(!record.baseFile.exists() && !File(record.baseFile.path + ".bak").exists() &&
            !File(record.baseFile.path + ".new").exists())
        val store = keys()
        check(!store.containsAlias(ALIAS))
        val plain = ByteBuffer.allocate(passphrase.size * 2)
        passphrase.forEach { plain.putChar(it) }
        try {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setUserAuthenticationRequired(false).build())
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, generator.generateKey())
            cipher.updateAAD(aad(expected))
            val encrypted = cipher.doFinal(plain.array())
            check(cipher.iv.size == 12)
            val bytes = ByteBuffer.allocate(1 + 12 + encrypted.size)
                .put(1.toByte()).put(cipher.iv).put(encrypted).array()
            val output = record.startWrite()
            try {
                output.write(bytes)
                output.fd.sync()
                requireCurrent(expected)
                record.finishWrite(output)
            } catch (failure: Throwable) {
                record.failWrite(output)
                throw failure
            }
            val checkSecret = open(expected)
            try { check(checkSecret.contentEquals(passphrase)) }
            finally { checkSecret.fill('\u0000') }
        } catch (failure: Throwable) {
            runCatching { clearLocked() }
            throw failure
        } finally { plain.array().fill(0) }
    }

    /** Caller must zero the returned array in finally. No worker uses this yet. */
    internal fun open(expected: V384DriveBackupState.Identity): CharArray = synchronized(lock) {
        requireCurrent(expected)
        val key = keys().getKey(ALIAS, null) as? SecretKey ?: error("Backup key missing")
        val bytes = record.openRead().use { input ->
            val buffer = ByteArray(542)
            var offset = 0
            while (offset < buffer.size) {
                val n = input.read(buffer, offset, buffer.size - offset)
                if (n < 0) break
                offset += n
            }
            check(offset in 53..541 && input.read() == -1)
            buffer.copyOf(offset)
        }
        require(bytes[0] == 1.toByte())
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOfRange(1, 13)))
        cipher.updateAAD(aad(expected))
        val plain = cipher.doFinal(bytes.copyOfRange(13, bytes.size))
        try {
            require(plain.size in 24..512 && plain.size % 2 == 0)
            requireCurrent(expected)
            val buffer = ByteBuffer.wrap(plain)
            CharArray(plain.size / 2) { buffer.getChar() }
        } finally { plain.fill(0) }
    }

    fun isReady(expected: V384DriveBackupState.Identity): Boolean = runCatching {
        val secret = open(expected)
        try { secret.size >= 12 } finally { secret.fill('\u0000') }
    }.getOrDefault(false)

    /** Explicit forget is scoped to current account; sign-in/out also invalidates it. */
    fun forget(expected: V384DriveBackupState.Identity) = synchronized(lock) {
        requireCurrent(expected)
        V386EncryptedDriveScheduler.cancel(app)
        clearLocked()
    }

    internal fun clearForAccountTransition() = synchronized(lock) { clearLocked() }

    private fun clearLocked() {
        // Destroy the key first: remaining ciphertext cannot be opened by this alias.
        keys().deleteEntry(ALIAS)
        record.delete()
        check(!keys().containsAlias(ALIAS) && !record.baseFile.exists() &&
            !File(record.baseFile.path + ".bak").exists() && !File(record.baseFile.path + ".new").exists())
    }

    private fun requireCurrent(expected: V384DriveBackupState.Identity) {
        check(account.identity() == expected) { "Account changed" }
    }

    private fun aad(expected: V384DriveBackupState.Identity): ByteArray =
        ("backlot-drive-key-v1:" + expected.generation + ":" + expected.userId).toByteArray(Charsets.UTF_8)

    private fun keys(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    companion object {
        private val lock = Any()
        private const val ALIAS = "backlot_encrypted_drive_wrap_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
