package com.framebynavin.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Tests the actual deletion service using only synthetic private files. */
@RunWith(AndroidJUnit4::class)
class V387ReviewedRecoveryCopyDeletionDeviceTest {
    @Test fun deletesOnlyConfirmedUnchangedCopyAndPreservesOtherRecoveryEvidence() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
        val root = File(app.filesDir, "creator_restore_recovery_v181")
        check(root.mkdirs() || root.isDirectory)
        val target = File(root, "pre-restore-${UUID.randomUUID()}.fbnbackup")
        val keep = File(root, "pre-restore-${UUID.randomUUID()}.fbnbackup")
        val marker = File(root, "pending.json.new")
        check(!marker.exists())
        target.writeText("synthetic copy to remove")
        keep.writeText("synthetic retained copy")
        try {
            val service = V387RecoveryCopyDeletion(app)
            val ticket = V387RecoveryCopyDeletionPolicy.ticket(target)
            assertTrue(runCatching { service.deleteReviewed(ticket, false) }.isFailure)
            assertTrue(target.isFile)
            assertTrue(runCatching {
                service.deleteReviewed(ticket.copy(bytes = ticket.bytes + 1L), true)
            }.isFailure)
            assertTrue(target.isFile)
            marker.writeText("synthetic interrupted journal")
            assertTrue(runCatching { service.deleteReviewed(ticket, true) }.isFailure)
            assertTrue(target.isFile)
            assertEquals("synthetic interrupted journal", marker.readText())
            check(marker.delete())
            assertTrue(service.deleteReviewed(ticket, true))
            assertFalse(target.exists())
            assertEquals("synthetic retained copy", keep.readText())
        } finally {
            // Cleanup only exact synthetic files created by this test.
            target.delete()
            keep.delete()
            marker.delete()
        }
    }
}
