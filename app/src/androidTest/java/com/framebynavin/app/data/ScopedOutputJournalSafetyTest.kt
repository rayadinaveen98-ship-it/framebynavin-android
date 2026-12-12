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
class ScopedOutputJournalSafetyTest {
    private val base = ApplicationProvider.getApplicationContext<Context>()
    private val prefix = "qa-output-claims-" + UUID.randomUUID() + "-"
    private val names = mutableSetOf<String>()
    private val app = object : ContextWrapper(base) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
            names.add(prefix + name)
            return base.getSharedPreferences(prefix + name, mode)
        }
    }
    private val project = "project"
    private val output = "output"
    private val rev = 4L
    private fun craft() = CreatorOutputCraftDraftStore(app)
    private fun learning() = CreatorOutputLearningDraftStore(app)
    @After fun cleanup() { names.forEach { base.deleteSharedPreferences(it) } }

    @Test fun competingCraftClaimsKeepBothAndRejectStaleClear() {
        val a = craft()
        val b = craft()
        assertNull(a.prepare(project, output, rev))
        assertNull(b.prepare(project, output, rev))
        val first = CreatorOutputCraftDraft(hook = "first")
        a.saveClaimed(project, output, rev, first)
        assertTrue(runCatching {
            b.saveClaimed(project, output, rev, CreatorOutputCraftDraft(hook = "second"))
        }.isFailure)
        assertTrue(runCatching { b.clearClaimed(project, output, rev) }.isFailure)
        assertEquals(first, craft().prepare(project, output, rev))
        assertTrue(b.heldRecords(project, output).values.single().contains("second"))
    }

    @Test fun competingLearningClaimsKeepBothAndRejectStaleClear() {
        val a = learning()
        val b = learning()
        a.prepare(project, output, rev)
        b.prepare(project, output, rev)
        val first = CreatorOutputLearningDraft(expectation = "first")
        a.saveClaimed(project, output, rev, first)
        assertTrue(runCatching {
            b.saveClaimed(project, output, rev, CreatorOutputLearningDraft(expectation = "second"))
        }.isFailure)
        assertTrue(runCatching { b.clearClaimed(project, output, rev) }.isFailure)
        assertEquals(first, learning().prepare(project, output, rev))
        assertTrue(b.heldRecords(project, output).values.single().contains("second"))
    }

    @Test fun legacyCraftWriteThenClearFencesLateClaim() {
        val a = craft()
        a.prepare(project, output, rev)
        val legacy = craft()
        legacy.save(project, output, rev, CreatorOutputCraftDraft(hook = "legacy"))
        legacy.clearExact(project, output, rev)
        assertTrue(runCatching {
            a.saveClaimed(project, output, rev, CreatorOutputCraftDraft(hook = "late"))
        }.isFailure)
        assertNull(craft().load(project, output, rev))
        assertTrue(a.heldRecords(project, output).values.single().contains("late"))
    }

    @Test fun legacyLearningWriteThenClearFencesLateClaim() {
        val a = learning()
        a.prepare(project, output, rev)
        val legacy = learning()
        legacy.save(project, output, rev, CreatorOutputLearningDraft(expectation = "legacy"))
        legacy.clear(project, output, rev)
        assertTrue(runCatching {
            a.saveClaimed(project, output, rev, CreatorOutputLearningDraft(expectation = "late"))
        }.isFailure)
        assertNull(learning().load(project, output, rev))
        assertTrue(a.heldRecords(project, output).values.single().contains("late"))
    }

    @Test fun earlierCraftRecordRetainedAndNewerRevisionCannotBeTakenOver() {
        val a = craft()
        a.save(project, output, rev, CreatorOutputCraftDraft(hook = "earlier"))
        val prefs = app.getSharedPreferences("creator_output_craft_drafts_cw4", Context.MODE_PRIVATE)
        val key = "cw4:${project.length}:$project:${output.length}:$output"
        val raw = prefs.getString(key, null)
        val b = craft()
        assertNull(b.prepare(project, output, rev + 1))
        assertEquals(raw, b.heldRecords(project, output).values.single())
        val newer = CreatorOutputCraftDraft(hook = "newer")
        b.saveClaimed(project, output, rev + 1, newer)
        assertTrue(runCatching { craft().prepare(project, output, rev) }.isFailure)
        assertEquals(newer, craft().load(project, output, rev + 1))
        assertTrue(b.heldRecords(project, "other").isEmpty())
    }

    @Test fun explicitLearningHoldRetainsRawAndReleasesExactClaim() {
        val a = learning()
        a.prepare(project, output, rev)
        a.saveClaimed(project, output, rev, CreatorOutputLearningDraft(expectation = "retained"))
        val prefs = app.getSharedPreferences("creator_output_learning_drafts_ux051e", Context.MODE_PRIVATE)
        val key = "learning:${project.length}:$project:${output.length}:$output"
        val raw = prefs.getString(key, null)
        a.requireClaimed(project, output, rev)
        a.holdClaimed(project, output, rev)
        assertEquals(raw, a.heldRecords(project, output).values.single())
        assertNull(a.load(project, output, rev))
        assertTrue(runCatching { a.requireClaimed(project, output, rev) }.isFailure)
    }

    @Test fun sessionFinishFailureRetainsSubmissionAndSuccessfulFinishFencesLateAutosave() = kotlinx.coroutines.runBlocking {
        val task = CreatorTask(id = project, title = "QA", platform = "YouTube", contentType = "Long video",
            dueLabel = "Later", status = TaskStatus.WORKING,
            workspace = CreatorContentWorkspace(revision = rev, deliverables = listOf(
                CreatorDeliverable(id = output, platform = "YouTube", format = "Long video", title = "QA output"))))
        val session = ScopedOutputEditorSession.craft(app, task, output, CreatorDataGate.generation(app))
        val submitted = CreatorOutputCraftDraft(versionLabel = "submitted")
        session.submit(submitted)
        assertTrue(runCatching { session.finish { session.flushSubmitted(); error("Simulated commit failure") } }.isFailure)
        assertEquals(submitted, craft().load(project, output, rev))
        assertTrue(session.autosave(CreatorOutputCraftDraft(versionLabel = "retry"), true))
        session.submit(submitted)
        session.finish { session.flushSubmitted(); session.requireSubmitted(); session.clearSubmitted() }
        assertFalse(session.autosave(CreatorOutputCraftDraft(versionLabel = "late"), true))
        assertNull(craft().load(project, output, rev))
    }

    @Test fun outputConflictExemptionIsLimitedToExactOutputAndOwner() {
        val c = craft()
        c.save(project, output, rev, CreatorOutputCraftDraft(hook = "own"))
        c.save(project, "other", rev, CreatorOutputCraftDraft(hook = "other"))
        learning().save(project, output, rev, CreatorOutputLearningDraft(expectation = "different owner"))
        val conflicts = WorkspaceDraftConflictPolicy.conflicts(app, project, rev,
            CreatorDataGate.generation(app),
            WorkspaceDraftConflictPolicy.Editor(WorkspaceDraftConflictPolicy.Owner.OUTPUT, outputId = output))
        assertEquals(setOf(WorkspaceDraftConflictPolicy.Owner.OUTPUT, WorkspaceDraftConflictPolicy.Owner.LEARNING),
            conflicts.map { it.owner }.toSet())
        c.clearExact(project, "other", rev)
        val remaining = WorkspaceDraftConflictPolicy.conflicts(app, project, rev,
            CreatorDataGate.generation(app),
            WorkspaceDraftConflictPolicy.Editor(WorkspaceDraftConflictPolicy.Owner.OUTPUT, outputId = output))
        assertEquals(listOf(WorkspaceDraftConflictPolicy.Owner.LEARNING), remaining.map { it.owner })
    }
}
