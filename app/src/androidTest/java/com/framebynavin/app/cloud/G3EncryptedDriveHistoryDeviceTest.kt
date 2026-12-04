package com.framebynavin.app.cloud

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.HardeningTestEnvironment
import com.framebynavin.app.personal.PersonalReminder
import com.framebynavin.app.personal.PersonalReminderStore
import java.io.File
import java.io.InputStream
import java.time.LocalDate
import java.time.LocalTime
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

            val coordinator = V386DriveRestoreReviewCoordinator(app)
            assertNotNull(runCatching { coordinator.review(identity, receipt, passphrase, false, transport) }.exceptionOrNull())
            assertEquals(1, reads)
            val selected = coordinator.review(identity, receipt, passphrase, true, transport)
            assertEquals(receipt, selected.receipt)
            assertEquals(identity, selected.identity)
            assertEquals(true, selected.localBaseline.valid)
            val inspection = selected.inspection
            assertFalse(inspection.canCommitUnifiedRestore)
            assertNotNull(runCatching { coordinator.recheck(selected, passphrase, false, transport) }.exceptionOrNull())
            val reminders = PersonalReminderStore(app)
            reminders.create(PersonalReminder(
                id = "ci-drive-baseline-drift", title = "Synthetic local change",
                startDate = LocalDate.of(2027, 1, 1), time = LocalTime.of(10, 0),
                createdAtMillis = 100L, updatedAtMillis = 100L,
            ))
            val drift = runCatching { coordinator.recheck(selected, passphrase, true, transport) }.exceptionOrNull()
            assertEquals("This phone changed since the backup review", drift?.message)
            assertEquals(2, reads)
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

            val otherReceipt = created.copy(fileId = "fixture_other_copy")
            state.recordVerified(identity, otherReceipt)
            val selection = V386SelectedDriveDeleteReview(
                identity, receipt, V383DriveInventoryEntry(receipt.fileId, 1L, receipt.encryptedBytes),
            )
            var deleteCalls = 0
            var definitiveProviderResult = false
            val deleteTransport = object : V386SelectedDriveDeleteTransport {
                override suspend fun requireCurrentAccount(expectedUserId: String) {
                    check(expectedUserId == owner)
                }
                override suspend fun deleteExactPrivateCopy(selection: V383DriveInventoryEntry): Boolean {
                    check(selection.fileId == receipt.fileId)
                    deleteCalls++
                    return definitiveProviderResult
                }
            }
            val deleter = V386SelectedDriveDeletion(app)
            assertNotNull(runCatching { deleter.delete(selection, false, deleteTransport) }.exceptionOrNull())
            assertNotNull(runCatching {
                deleter.delete(selection.copy(verifiedReceipt = forgedSelection), true, deleteTransport)
            }.exceptionOrNull())
            assertEquals(0, deleteCalls)
            assertFalse(deleter.delete(selection, true, deleteTransport))
            assertEquals(1, deleteCalls)
            assertEquals(setOf(receipt.fileId, otherReceipt.fileId), state.read(identity).receipts.map { it.fileId }.toSet())
            definitiveProviderResult = true
            assertEquals(true, deleter.delete(selection, true, deleteTransport))
            assertEquals(2, deleteCalls)
            assertEquals(listOf(otherReceipt.fileId), state.read(identity).receipts.map { it.fileId })
            assertNotNull(runCatching { deleter.delete(selection, true, deleteTransport) }.exceptionOrNull())
            assertEquals(2, deleteCalls)

            val remainingReceipt = state.read(identity).receipts.single()
            val remainingSelection = V386SelectedDriveDeleteReview(identity, remainingReceipt,
                V383DriveInventoryEntry(remainingReceipt.fileId, 1L, remainingReceipt.encryptedBytes))
            local.invalidateOperations()
            local.saveSession(fixtureSession(other))
            assertNotNull(runCatching {
                transfer.inspectVerifiedCopy(identity, remainingReceipt, passphrase, transport)
            }.exceptionOrNull())
            assertNotNull(runCatching { deleter.delete(remainingSelection, true, deleteTransport) }.exceptionOrNull())
            assertEquals(2, deleteCalls)
            assertNotNull(runCatching { coordinator.recheck(selected, passphrase, true, transport) }.exceptionOrNull())
            assertEquals(3, reads)
            assertEquals(1, writes)
        } finally {
            passphrase.fill('\u0000')
            uploaded.fill(0)
            local.clearSession()
        }
    }
}
