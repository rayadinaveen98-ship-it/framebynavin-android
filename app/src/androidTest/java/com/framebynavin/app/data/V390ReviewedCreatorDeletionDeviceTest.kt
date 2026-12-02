package com.framebynavin.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Actual TaskStore and cleanup service; disposable offline CI emulator only. */
@RunWith(AndroidJUnit4::class)
class V390ReviewedCreatorDeletionDeviceTest {
    @Test fun exactRemovalPersistsCleanupIntentAndRejectsIdReuseUntilReplay() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val store = TaskStore(app)
        check(store.load().isEmpty() && store.pendingReviewedProjectDeletionIds().isEmpty())
        val remove = CreatorTask(
            id = "v390-delete", title = "Synthetic project", platform = "YouTube",
            contentType = "Long-form", dueLabel = "Tomorrow",
        )
        val keep = remove.copy(id = "v390-keep", title = "Keep unrelated project")
        store.mutate { listOf(remove, keep) }
        val before = store.load()
        val reviewed = before.single { it.id == remove.id }
        val retained = before.single { it.id == keep.id }
        val epoch = CreatorDataGate.generation(app)
        assertTrue(runCatching {
            store.applyDelta(before, listOf(retained), epoch,
                listOf(reviewed.copy(title = "Stale reviewed title")))
        }.isFailure)
        assertEquals(before, store.load())
        assertTrue(store.pendingReviewedProjectDeletionIds().isEmpty())
        assertTrue(runCatching {
            store.applyDelta(before, emptyList(), epoch, listOf(reviewed))
        }.isFailure)
        assertEquals(before, store.load())
        store.applyDelta(before, listOf(retained), epoch, listOf(reviewed))
        val reopened = TaskStore(app)
        assertEquals(listOf(keep.id), reopened.load().map { it.id })
        assertEquals(setOf(remove.id), reopened.pendingReviewedProjectDeletionIds())
        assertTrue(runCatching { reopened.mutate { it + reviewed } }.isFailure)
        assertTrue(runCatching { CreatorBackupManager(app).createBackup() }.isFailure)
        V390CreatorProjectDeletionCleanup(app).reconcile()
        V390CreatorProjectDeletionCleanup(app).reconcile()
        assertTrue(reopened.pendingReviewedProjectDeletionIds().isEmpty())
        assertEquals(listOf(keep.id), reopened.load().map { it.id })
    }

}

/** Run independently on a separately cleared emulator profile. */
@RunWith(AndroidJUnit4::class)
class V391ReviewedCreatorDeletionDeviceTest {
    @Test fun centralSelectionRequiresConfirmationAndCurrentGeneration() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val store = TaskStore(app)
        check(store.load().isEmpty() && store.pendingReviewedProjectDeletionIds().isEmpty())
        val selected = CreatorTask(
            id = "v391-ci-selected", title = "Selected synthetic project",
            platform = "YouTube", contentType = "Long-form", dueLabel = "Tomorrow",
        )
        val keep = selected.copy(id = "v391-ci-keep", title = "Keep synthetic project")
        store.mutate { listOf(selected, keep) }
        val service = V391ReviewedCreatorDeletion(app)
        val snapshot = service.selection()
        assertEquals(setOf(selected.id, keep.id), snapshot.projects.map { it.id }.toSet())
        val reviewed = snapshot.copy(projects = snapshot.projects.filter { it.id == selected.id })
        assertTrue(runCatching { service.deleteReviewed(reviewed, false) }.isFailure)
        assertTrue(runCatching {
            service.deleteReviewed(reviewed.copy(generation = reviewed.generation + 1L), true)
        }.isFailure)
        assertEquals(2, store.load().size)
        assertEquals(0, service.pendingCount())
        val receipt = service.deleteReviewed(reviewed, true)
        assertEquals(1, receipt.removedCount)
        assertFalse(receipt.cleanupPending)
        assertEquals(listOf(keep.id), store.load().map { it.id })
        assertEquals(0, service.pendingCount())
        assertTrue(runCatching { service.deleteReviewed(reviewed, true) }.isFailure)
    }

}
