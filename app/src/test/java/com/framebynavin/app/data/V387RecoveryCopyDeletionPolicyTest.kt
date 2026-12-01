package com.framebynavin.app.data

import java.nio.file.Files
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V387RecoveryCopyDeletionPolicyTest {
    @Test fun exactReviewedCopyResolvesWithoutChangingSibling() {
        val root = Files.createTempDirectory("v387-review-").toFile()
        try {
            val selected = root.resolve("pre-restore-${UUID.randomUUID()}.fbnbackup").apply { writeText("selected") }
            val sibling = root.resolve("pre-restore-${UUID.randomUUID()}.fbnbackup").apply { writeText("sibling") }
            assertEquals(selected, V387RecoveryCopyDeletionPolicy.resolve(root, V387RecoveryCopyDeletionPolicy.ticket(selected)))
            assertEquals("sibling", sibling.readText())
            assertTrue(selected.exists())
        } finally { root.deleteRecursively() }
    }

    @Test fun staleSelectionAndPendingRestoreAreRejected() {
        val root = Files.createTempDirectory("v387-pending-").toFile()
        try {
            val selected = root.resolve("pre-restore-${UUID.randomUUID()}.fbnbackup").apply { writeText("original") }
            val ticket = V387RecoveryCopyDeletionPolicy.ticket(selected)
            selected.appendText("changed")
            assertTrue(runCatching { V387RecoveryCopyDeletionPolicy.resolve(root, ticket) }.isFailure)
            val refreshed = V387RecoveryCopyDeletionPolicy.ticket(selected)
            listOf("pending.json", "pending.json.bak", "pending.json.new", selected.name + ".new").forEach { name ->
                val pending = root.resolve(name).apply { writeText("evidence") }
                assertTrue(runCatching { V387RecoveryCopyDeletionPolicy.resolve(root, refreshed) }.isFailure)
                assertTrue(pending.delete())
            }
            assertTrue(selected.exists())
        } finally { root.deleteRecursively() }
    }

    @Test fun arbitraryPathsCannotBecomeDeletionTargets() {
        val root = Files.createTempDirectory("v387-path-").toFile()
        try {
            val other = root.resolve("other.json").apply { writeText("retain") }
            assertTrue(runCatching {
                V387RecoveryCopyDeletionPolicy.resolve(root, V387RecoveryCopyDeletionPolicy.ticket(other))
            }.isFailure)
            assertTrue(other.exists())
        } finally { root.deleteRecursively() }
    }
}
