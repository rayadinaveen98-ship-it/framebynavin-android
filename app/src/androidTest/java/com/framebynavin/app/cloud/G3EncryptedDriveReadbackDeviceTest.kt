package com.framebynavin.app.cloud

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.HardeningTestEnvironment
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real encrypted archive engine with a synthetic, offline transport. */
@RunWith(AndroidJUnit4::class)
class G3EncryptedDriveReadbackDeviceTest {
    private val owner = "11111111-1111-4111-8111-111111111111"

    @Test fun exactReadbackProducesVerifiedReceipt() = runFixture(false, false)

    @Test fun corruptedReadbackDoesNotProduceReceipt() = runFixture(true, false)

    @Test fun accountSwitchDoesNotProduceReceipt() = runFixture(false, true)

    private fun runFixture(corrupt: Boolean, switchOwner: Boolean): Unit = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val store = CloudLocalStore(app)
        check(store.loadSession() == null)
        store.saveSession(CloudSession(owner, "", "", "", "synthetic-access", "synthetic-refresh", Long.MAX_VALUE))
        val generation = store.generation()
        val passphrase = "disposable-drive-fixture-only".toCharArray()
        var uploaded = byteArrayOf()
        var creates = 0
        var downloads = 0
        val transport = object : V383AccountBoundDriveTransport {
            override suspend fun requireCurrentAccount(expectedUserId: String) {
                check(expectedUserId == owner)
            }

            override suspend fun createEncryptedCopy(name: String, source: File): String {
                check(name.startsWith("backlot-encrypted-v1-"))
                creates++
                check(source.length() in 1L..8_388_608L)
                uploaded = source.readBytes()
                return "fixture_copy"
            }

            override suspend fun downloadEncryptedCopy(fileId: String, consume: suspend (InputStream) -> Unit) {
                check(fileId == "fixture_copy")
                downloads++
                val bytes = uploaded.copyOf()
                if (corrupt) bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
                bytes.inputStream().use { consume(it) }
                if (switchOwner) {
                    store.invalidateOperations()
                    store.saveSession(CloudSession("22222222-2222-4222-8222-222222222222", "", "", "",
                        "synthetic-other", "synthetic-refresh-other", Long.MAX_VALUE))
                }
            }
        }
        try {
            val result = runCatching {
                V383EncryptedDriveTransfer(app).createVerifiedCopy(owner, generation, passphrase, transport)
            }
            assertEquals(1, creates)
            assertEquals(1, downloads)
            if (corrupt || switchOwner) {
                assertNotNull(result.exceptionOrNull())
                if (corrupt) assertEquals("Drive copy integrity mismatch", result.exceptionOrNull()?.message)
            } else {
                val receipt = result.getOrThrow()
                val digest = MessageDigest.getInstance("SHA-256").digest(uploaded)
                    .joinToString("") { "%02x".format(it.toInt() and 255) }
                assertEquals(owner, receipt.accountUserId)
                assertEquals(generation, receipt.accountGeneration)
                assertEquals("fixture_copy", receipt.fileId)
                assertEquals(uploaded.size.toLong(), receipt.encryptedBytes)
                assertEquals(digest, receipt.encryptedSha256)
            }
        } finally {
            passphrase.fill('\u0000')
            uploaded.fill(0)
            store.clearSession()
        }
    }
}
