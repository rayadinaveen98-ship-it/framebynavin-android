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
