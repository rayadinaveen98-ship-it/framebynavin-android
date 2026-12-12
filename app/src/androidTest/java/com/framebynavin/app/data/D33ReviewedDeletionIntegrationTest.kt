package com.framebynavin.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Real canonical deletion and restore on a disposable opt-in emulator only. */
@RunWith(AndroidJUnit4::class)
class D33ReviewedDeletionIntegrationTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun reviewedDeletionReplayFencesLateDraftAndRestoredProjectCanEditAgain() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val tasks = TaskStore(context)
        val backups = CreatorBackupManager(context)
        val original = backups.createBackup()
        val id = "d33-deleted-" + UUID.randomUUID()
        val other = "d33-retained-" + UUID.randomUUID()
        val draft = CreatorContentWorkspace(revision = 4L, promise = "unfinished")
        fun project(key: String) = CreatorTask(
            id = key, title = "Synthetic test project", platform = "YouTube",
            contentType = "Long-form", dueLabel = "Later", workspace = draft,
        )
        try {
            tasks.mutate { it + project(id) + project(other) }
            val before = tasks.load()
            val selected = before.single { it.id == id }
            val restorePoint = backups.createBackup()
            val epoch = CreatorDataGate.generation(context)
            val old = CreatorEditorDraftStore(context)
            old.saveProject(id, selected.workspace.revision, selected.workspace)
            val otherDraft = before.single { it.id == other }.workspace
            old.saveProject(other, otherDraft.revision, otherDraft)
            tasks.applyDelta(before, before.filterNot { it.id == id }, epoch,
                reviewedProjectDeletion = listOf(selected))
            assertTrue(id in tasks.pendingReviewedProjectDeletionIds())
            assertTrue(tasks.load().none { it.id == id })
            // A writer queued before canonical deletion can still arrive before
            // replay. The authorized replay must remove even this latest copy.
            old.saveProject(id, selected.workspace.revision, selected.workspace.copy(promise = "late"))
            V390CreatorProjectDeletionCleanup(context).reconcile()
            assertTrue(tasks.pendingReviewedProjectDeletionIds().isEmpty())
            assertNull(old.loadProject(id, selected.workspace.revision))
            assertEquals(otherDraft, old.loadProject(other, otherDraft.revision))
            assertTrue(runCatching {
                old.saveProject(id, selected.workspace.revision, selected.workspace)
            }.exceptionOrNull() is CreatorWriteConflict)
            assertEquals(epoch, CreatorDataGate.generation(context))
            V390CreatorProjectDeletionCleanup(context).reconcile()
            CreatorDataGate.nonCancellable { backups.restore(restorePoint) }
            val restored = tasks.load().single { it.id == id }
            assertNotEquals(epoch, CreatorDataGate.generation(context))
            assertTrue(runCatching {
                old.saveProject(id, restored.workspace.revision, restored.workspace)
            }.exceptionOrNull() is CreatorWriteConflict)
            val fresh = CreatorEditorDraftStore(context)
            val freshDraft = restored.workspace.copy(promise = "fresh restored edit")
            fresh.saveProject(id, restored.workspace.revision, freshDraft)
            assertEquals(freshDraft, fresh.loadProject(id, restored.workspace.revision))
            fresh.clearProject(id)
        } finally {
            V390CreatorProjectDeletionCleanup(context).reconcile()
            CreatorDataGate.nonCancellable { backups.restore(original) }
        }
    }
}
