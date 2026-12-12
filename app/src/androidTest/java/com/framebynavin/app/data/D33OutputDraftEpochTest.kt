package com.framebynavin.app.data

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class D33OutputDraftEpochTest {
    // Keep the generation and journals isolated from all actual creator data.
    private val base = ApplicationProvider.getApplicationContext<Context>()
    private val prefix = "d33-output-test-" + UUID.randomUUID() + "-"
    private val names = mutableSetOf<String>()
    private val isolated = object : ContextWrapper(base) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
            names.add(prefix + name)
            return base.getSharedPreferences(prefix + name, mode)
        }
    }

    @After fun cleanup() {
        names.forEach { base.deleteSharedPreferences(it) }
    }

    @Test fun staleOutputCraftCannotSaveOrExplicitlyDiscardNewEpochDraft() {
        val old = CreatorOutputCraftDraftStore(isolated)
        old.save("project", "output", 4L, CreatorOutputCraftDraft(hook = "old"))
        CreatorDataGate.invalidate(isolated)
        val current = CreatorOutputCraftDraftStore(isolated)
        assertNull(current.load("project", "output", 4L))
        val expected = CreatorOutputCraftDraft(hook = "current")
        current.save("project", "output", 4L, expected)
        assertTrue(runCatching {
            old.save("project", "output", 4L, CreatorOutputCraftDraft(hook = "stale"))
        }.exceptionOrNull() is CreatorWriteConflict)
        assertTrue(runCatching {
            old.clear("project", "output", explicitDiscard = true)
        }.exceptionOrNull() is CreatorWriteConflict)
        assertEquals(expected, current.load("project", "output", 4L))
        current.clear("project", "output")
        assertNull(current.load("project", "output", 4L))
    }

    @Test fun exactOutputCleanupPreservesOlderAndNewerRevisionDrafts() {
        val journal = CreatorOutputCraftDraftStore(isolated)
        val expected = CreatorOutputCraftDraft(hook = "retained")
        journal.save("project", "output", 4L, expected)
        journal.clearExact("project", "output", 5L)
        assertEquals(expected, journal.load("project", "output", 4L))
        journal.clearExact("project", "output", 3L)
        assertEquals(expected, journal.load("project", "output", 4L))
        journal.clearExact("project", "output", 4L)
        assertNull(journal.load("project", "output", 4L))
    }

    @Test fun exactOutputCleanupWithCapturedEpochRejectsPostRestoreRecord() {
        val oldEpoch = CreatorDataGate.generation(isolated)
        CreatorDataGate.invalidate(isolated)
        val current = CreatorOutputCraftDraftStore(isolated)
        val expected = CreatorOutputCraftDraft(hook = "new epoch")
        current.save("project", "output", 4L, expected)
        assertTrue(runCatching {
            CreatorOutputCraftDraftStore(isolated, oldEpoch).clearExact("project", "output", 4L)
        }.exceptionOrNull() is CreatorWriteConflict)
        assertEquals(expected, current.load("project", "output", 4L))
    }

    @Test fun learningCleanupWithCapturedEpochCannotClearPostRestoreDraft() {
        val oldEpoch = CreatorDataGate.generation(isolated)
        CreatorDataGate.invalidate(isolated)
        val current = CreatorOutputLearningDraftStore(isolated)
        val expected = CreatorOutputLearningDraft(expectation = "Retain after restore")
        current.save("project", "output", 4L, expected)
        assertTrue(runCatching {
            CreatorOutputLearningDraftStore(isolated, oldEpoch).clearSaved("project", "output", 4L)
        }.exceptionOrNull() is CreatorWriteConflict)
        assertEquals(expected, current.load("project", "output", 4L))
    }

    @Test fun staleLearningCannotSaveOrClearNewEpochDraft() {
        val old = CreatorOutputLearningDraftStore(isolated)
        old.save("project", "output", 4L, CreatorOutputLearningDraft(expectation = "old"))
        CreatorDataGate.invalidate(isolated)
        val current = CreatorOutputLearningDraftStore(isolated)
        assertNull(current.load("project", "output", 4L))
        val expected = CreatorOutputLearningDraft(expectation = "current")
        current.save("project", "output", 4L, expected)
        assertTrue(runCatching {
            old.save("project", "output", 4L, CreatorOutputLearningDraft(expectation = "stale"))
        }.exceptionOrNull() is CreatorWriteConflict)
        assertTrue(runCatching {
            old.clear("project", "output", 4L)
        }.exceptionOrNull() is CreatorWriteConflict)
        assertEquals(expected, current.load("project", "output", 4L))
        current.clearSaved("project", "output", 4L)
        assertNull(current.load("project", "output", 4L))
    }
}
