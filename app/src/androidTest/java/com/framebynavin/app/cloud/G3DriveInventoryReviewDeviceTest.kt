package com.framebynavin.app.cloud

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.HardeningTestEnvironment
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Emulator only, with a synthetic inventory transport. No external provider calls. */
@RunWith(AndroidJUnit4::class)
class G3DriveInventoryReviewDeviceTest {
    @Test fun reviewRequiresExplicitOpenAndRefusesChangedAccountDuringRead() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val local = CloudLocalStore(app)
        check(local.loadSession() == null)
        val owner = "11111111-1111-4111-8111-111111111111"
        val other = "22222222-2222-4222-8222-222222222222"
        fun session(id: String) =
            CloudSession(id, "", "", "", "synthetic-access", "synthetic-refresh", Long.MAX_VALUE)
        try {
            local.saveSession(session(owner))
            val state = V384DriveBackupState(app)
            val identity = checkNotNull(state.identity())
            val coordinator = V386BackupInventoryReviewCoordinator(app)
            var reads = 0
            var switchOwner = false
            val transport = object : V386DriveInventoryTransport {
                override suspend fun requireCurrentAccount(expectedUserId: String) {
                    check(expectedUserId == owner && state.identity() == identity)
                }
                override suspend fun listEncryptedCopies(pageToken: String?): V383DriveInventoryPage {
                    check(pageToken == null)
                    requireCurrentAccount(owner)
                    reads++
                    if (switchOwner) {
                        local.invalidateOperations()
                        local.saveSession(session(other))
                    }
                    return V383DriveInventoryPage(listOf(V383DriveInventoryEntry("fixture", 1L, 2048L)), null)
                }
                override suspend fun createEncryptedCopy(name: String, source: File): String =
                    error("A read-only inventory must not upload")
                override suspend fun downloadEncryptedCopy(fileId: String, consume: suspend (InputStream) -> Unit) {
                    error("Inventory must not download an archive")
                }
            }
            assertTrue(runCatching { coordinator.review(identity, false, transport) }.isFailure)
            assertEquals(0, reads)
            val response = coordinator.review(identity, true, transport)
            assertEquals(V386InventoryMatch.NO_LOCAL_RECEIPT, response.remote.single().match)
            assertTrue(state.read(identity).receipts.isEmpty())
            assertEquals(1, reads)
            switchOwner = true
            assertTrue(runCatching { coordinator.review(identity, true, transport) }.isFailure)
            assertEquals(2, reads)
            val otherIdentity = checkNotNull(state.identity())
            assertEquals(other, otherIdentity.userId)
            assertTrue(state.read(otherIdentity).receipts.isEmpty())
            assertTrue(runCatching { coordinator.review(identity, true, transport) }.isFailure)
            assertEquals(2, reads)
        } finally {
            local.clearSession()
        }
    }
}
