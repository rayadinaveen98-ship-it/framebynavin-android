package com.framebynavin.app.data

import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V382RecoveryEvidenceGuardTest {
    @Test fun cleanDirectoryDoesNotBlock() {
        val root = Files.createTempDirectory("v382-clean-").toFile()
        try {
            assertFalse(V382RecoveryEvidenceGuard.blocksNewOperations(root))
            root.resolve("unrelated-file").writeText("keep")
            assertFalse(V382RecoveryEvidenceGuard.blocksNewOperations(root))
        } finally { root.deleteRecursively() }
    }

    @Test fun eachCombinedEvidenceRootBlocksEvenWhenIncomplete() {
        val roots = listOf(
            "backlot-unified-owner-restore-preparation-v1",
            "backlot-unified-owner-recovery-escrow-v1",
            "backlot-unified-cross-domain-restore-journal-v1",
            "backlot-unified-owner-recovery-decision-v1",
        )
        val root = Files.createTempDirectory("v382-evidence-").toFile()
        try {
            roots.forEach { name ->
                val evidence = root.resolve(name)
                assertTrue(evidence.mkdir())
                assertTrue(V382RecoveryEvidenceGuard.blocksNewOperations(root))
                assertTrue(evidence.delete())
                assertTrue(evidence.createNewFile())
                assertTrue(V382RecoveryEvidenceGuard.blocksNewOperations(root))
                assertTrue(evidence.delete())
            }
            assertFalse(V382RecoveryEvidenceGuard.blocksNewOperations(root))
        } finally { root.deleteRecursively() }
    }

    @Test fun bothStandalonePersonalJournalsBlockResetEvenWhenEmptyOrTorn() {
        val root = Files.createTempDirectory("v382-native-").toFile()
        try {
            for (name in listOf(
                "backlot-personal-active-restore-transaction",
                "backlot-personal-active-restore-transaction-v2",
            )) {
                val marker = root.resolve(name)
                assertTrue(marker.mkdir())
                assertTrue(V382RecoveryEvidenceGuard.blocksNewOperations(root))
                assertTrue(marker.delete())
                marker.writeText("interrupted")
                assertTrue(V382RecoveryEvidenceGuard.blocksNewOperations(root))
                assertTrue(marker.delete())
            }
            assertFalse(V382RecoveryEvidenceGuard.blocksNewOperations(root))
        } finally { root.deleteRecursively() }
    }

    @Test fun creatorActiveAtomicJournalBlocksButRetainedCopyDoesNot() {
        val root = Files.createTempDirectory("v382-creator-").toFile()
        try {
            val dir = root.resolve("creator_restore_recovery_v181")
            assertTrue(dir.mkdir())
            val retained = dir.resolve("pre-restore-12345678-1234-1234-1234-123456789abc.fbnbackup")
            retained.writeText("retained owner backup")
            assertFalse(V382RecoveryEvidenceGuard.blocksNewOperations(root))
            for (name in listOf("pending.json", "pending.json.bak", "pending.json.new")) {
                val marker = dir.resolve(name)
                marker.writeText("interrupted")
                assertTrue(V382RecoveryEvidenceGuard.blocksNewOperations(root))
                assertTrue(marker.delete())
            }
            assertTrue(retained.isFile)
            assertFalse(V382RecoveryEvidenceGuard.blocksNewOperations(root))
        } finally { root.deleteRecursively() }
    }

    @Test fun malformedCreatorRecoveryDirectoryFailsClosed() {
        val root = Files.createTempDirectory("v382-malformed-").toFile()
        try {
            root.resolve("creator_restore_recovery_v181").writeText("unexpected")
            assertTrue(V382RecoveryEvidenceGuard.blocksNewOperations(root))
        } finally { root.deleteRecursively() }
    }

    @Test fun historicalCopiesAreNotActiveRecovery() {
        val root = Files.createTempDirectory("v382-history-").toFile()
        try {
            val history = root.resolve("history")
            assertTrue(history.mkdir())
            assertTrue(history.resolve("backlot-unified-cross-domain-restore-journal-v1").mkdir())
            assertFalse(V382RecoveryEvidenceGuard.blocksNewOperations(root))
        } finally { root.deleteRecursively() }
    }
}
