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
