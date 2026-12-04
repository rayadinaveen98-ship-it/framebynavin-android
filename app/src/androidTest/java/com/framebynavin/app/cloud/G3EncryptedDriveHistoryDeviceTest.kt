package com.framebynavin.app.cloud

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.HardeningTestEnvironment
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/** Offline read-only review of an exact previously verified encrypted copy. */
@RunWith(AndroidJUnit4::class)
class G3EncryptedDriveHistoryDeviceTest {
    @Test fun selectedReceiptSupportsReadOnlyInspection() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val local = CloudLocalStore(app)
        check(local.loadSession() == null)
        val owner = "11111111-1111-4111-8111-111111111111"
        val other = "22222222-2222-4222-8222-222222222222"
        fun fixtureSession(id: String) =
            CloudSession(id, "", "", "", "synthetic-access", "synthetic-refresh", Long.MAX_VALUE)
        local.saveSession(fixtureSession(owner))
        val state = V384DriveBackupState(app)
        val identity = requireNotNull(state.identity())
        val passphrase = "disposable-drive-history-fixture".toCharArray()
        var uploaded = byteArrayOf()
        var reads = 0
        var writes = 0
        var truncated = false
        val transport = object : V383AccountBoundDriveTransport {
            override suspend fun requireCurrentAccount(expectedUserId: String) {
                check(expectedUserId == owner)
            }

            override suspend fun createEncryptedCopy(name: String, source: File): String {
                writes++
                check(source.length() in 1L..8_388_608L)
                uploaded = source.readBytes()
                return "fixture_history_copy"
            }

            override suspend fun downloadEncryptedCopy(fileId: String, consume: suspend (InputStream) -> Unit) {
                reads++
                check(fileId == "fixture_history_copy")
                uploaded.inputStream(0, uploaded.size - if (truncated) 1 else 0).use { consume(it) }
            }
        }
        try {
            val transfer = V383EncryptedDriveTransfer(app)
            val created = transfer.createVerifiedCopy(owner, identity.generation, passphrase, transport)
            state.recordVerified(identity, created)
            val receipt = state.read(identity).receipts.single()

            val inspection = transfer.inspectVerifiedCopy(identity, receipt, passphrase, transport)
            assertFalse(inspection.canCommitUnifiedRestore)
            assertEquals(created.preview.creatorBytes, inspection.backup.creatorBytes)
            assertEquals(created.preview.personalBytes, inspection.backup.personalBytes)

            val forgedSelection = receipt.copy(encryptedBytes = receipt.encryptedBytes + 1)
            assertNotNull(runCatching {
                transfer.inspectVerifiedCopy(identity, forgedSelection, passphrase, transport)
            }.exceptionOrNull())
            assertEquals(2, reads)

            truncated = true
            val truncation = runCatching {
                transfer.inspectVerifiedCopy(identity, receipt, passphrase, transport)
            }.exceptionOrNull()
            assertEquals("Downloaded copy is truncated", truncation?.message)
            assertEquals(listOf(receipt), state.read(identity).receipts)

            local.invalidateOperations()
            local.saveSession(fixtureSession(other))
            assertNotNull(runCatching {
                transfer.inspectVerifiedCopy(identity, receipt, passphrase, transport)
            }.exceptionOrNull())
            assertEquals(3, reads)
            assertEquals(1, writes)
        } finally {
            passphrase.fill('\u0000')
            uploaded.fill(0)
            local.clearSession()
        }
    }
}
