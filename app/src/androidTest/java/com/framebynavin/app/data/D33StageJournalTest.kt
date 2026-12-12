package com.framebynavin.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class D33StageJournalTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val projectId = "d33-stage-test-" + UUID.randomUUID()
    private val prefs = context.getSharedPreferences("creator_stage_drafts_cw3", Context.MODE_PRIVATE)
    private val task = CreatorTask(id = projectId, title = "Film", platform = "YouTube",
        contentType = "Long-form", dueLabel = "", workspace = CreatorContentWorkspace(revision = 4),
        contentDna = CreatorContentDna(creatorModeId = "film_entertainment", archetypeId = "analysis",
            platform = "YouTube", deliveryFormat = "Long-form"))
    private val template = CreatorWorkflowEngine.templateFor(task)
    private val stageId = template.stages.first().id
    private val key = "stage:${projectId.length}:$projectId:${template.id.length}:${template.id}:${stageId.length}:$stageId"
    private fun work(text: String) = CreatorStageWork(template.id, stageId, notes = text)
    private fun journal() = CreatorStageDraftStore(context)
    private fun open(project: CreatorTask = task, selected: String = stageId) =
        StageEditorSession.open(context, project, selected, CreatorDataGate.generation(context))

    @After fun cleanTestRecords() {
        val edit = prefs.edit()
        prefs.all.keys.filter { it == key || it == "mutation:$key" || it.startsWith("held:$key:") }
            .forEach { edit.remove(it) }
        assertTrue(edit.commit())
    }

    @Test fun independentEditorsRetainCompetingDraftAndRejectStaleClear() {
        val a = journal()
        val b = journal()
        assertNull(a.prepare(projectId, 4, template.id, stageId))
        assertNull(b.prepare(projectId, 4, template.id, stageId))
        a.saveClaimed(projectId, 4, work("First"))
        assertTrue(runCatching { b.saveClaimed(projectId, 4, work("Second")) }.isFailure)
        assertTrue(runCatching { b.clearClaimed(projectId, 4, template.id, stageId) }.isFailure)
        assertEquals(work("First"), journal().load(projectId, 4, template.id, stageId))
        assertEquals(1, b.heldCount(projectId, template.id, stageId))
        val retained = prefs.all.filterKeys { it.startsWith("held:$key:") }.values.single().toString()
        assertTrue(retained.contains("Second"))
    }

    @Test fun writeThenClearCannotBeResurrectedByStaleClaim() {
        val a = journal()
        val b = journal()
        a.prepare(projectId, 4, template.id, stageId)
        b.prepare(projectId, 4, template.id, stageId)
        a.saveClaimed(projectId, 4, work("First"))
        a.clearClaimed(projectId, 4, template.id, stageId)
        assertTrue(runCatching { b.saveClaimed(projectId, 4, work("Late")) }.isFailure)
        assertNull(journal().load(projectId, 4, template.id, stageId))
        assertEquals(1, b.heldCount(projectId, template.id, stageId))
    }

    @Test fun priorRevisionRetainedExactlyAndNewerClaimCannotBeTakenOver() {
        val a = journal()
        a.prepare(projectId, 4, template.id, stageId)
        a.saveClaimed(projectId, 4, work("Earlier"))
        val raw = prefs.getString(key, null)
        val b = journal()
        assertNull(b.prepare(projectId, 5, template.id, stageId))
        assertEquals(raw, prefs.all.filterKeys { it.startsWith("held:$key:") }.values.single())
        b.saveClaimed(projectId, 5, work("Newer"))
        assertTrue(runCatching { journal().prepare(projectId, 4, template.id, stageId) }.isFailure)
        assertTrue(runCatching { a.clearClaimed(projectId, 4, template.id, stageId) }.isFailure)
        assertEquals(work("Newer"), journal().load(projectId, 5, template.id, stageId))
    }

    @Test fun malformedRawRecordIsRetainedWithoutRebase() {
        val raw = "unreadable-" + UUID.randomUUID()
        assertTrue(prefs.edit().putString(key, raw).commit())
        assertNull(journal().prepare(projectId, 4, template.id, stageId))
        assertNull(prefs.getString(key, null))
        assertEquals(raw, prefs.all.filterKeys { it.startsWith("held:$key:") }.values.single())
    }

    @Test fun failedFinishRetainsDraftAndSuccessfulFinishFencesLateAutosave() = runBlocking {
        val session = open()
        val submitted = work("Submitted")
        assertTrue(runCatching {
            session.finish {
                session.journal.saveClaimed(projectId, 4, submitted)
                error("Simulated canonical write failure")
            }
        }.isFailure)
        assertEquals(submitted, open().recovered)
        assertTrue(session.autosave(work("Retry"), work("")))
        session.finish { session.journal.clearClaimed(projectId, 4, template.id, stageId) }
        assertFalse(session.autosave(work("Late"), work("")))
        assertNull(journal().load(projectId, 4, template.id, stageId))
    }

    @Test fun invalidAndClosedStageOpenDoNotTouchActiveJournal() = runBlocking {
        val session = open()
        assertTrue(session.autosave(work("Unsaved"), work("")))
        val raw = prefs.getString(key, null)
        assertTrue(runCatching { open(task.copy(status = TaskStatus.DONE)) }.isFailure)
        assertTrue(runCatching { open(selected = "invalid-stage") }.isFailure)
        assertEquals(raw, prefs.getString(key, null))
        assertEquals(work("Unsaved"), open().recovered)
    }

    @Test fun cleanClaimDoesNotInvalidateAnotherCleanClaim() = runBlocking {
        val a = open()
        val b = open()
        assertTrue(a.autosave(work(""), work("")))
        assertTrue(b.autosave(work("Other editor"), work("")))
        assertTrue(runCatching {
            a.finish { a.journal.clearClaimed(projectId, 4, template.id, stageId) }
        }.isFailure)
        assertEquals(work("Other editor"), journal().load(projectId, 4, template.id, stageId))
    }

    @Test fun explicitHoldReleasesActiveClaimAndRetainsOriginalBytesForReview() {
        val a = journal()
        a.prepare(projectId, 4, template.id, stageId)
        val submitted = work("Retain stage work")
        a.saveClaimed(projectId, 4, submitted)
        val raw = prefs.getString(key, null)
        a.holdClaimed(projectId, 4, template.id, stageId)
        assertNull(journal().load(projectId, 4, template.id, stageId))
        val retained = a.heldPreviews(projectId, template.id, stageId).single()
        assertEquals(4L, retained.revision)
        assertEquals(submitted, retained.work)
        assertEquals(raw, a.heldRawForExport(projectId, template.id, stageId, retained.sourceId))
        assertEquals(1, a.heldCount(projectId, template.id, stageId))
    }

    @Test fun staleClaimCannotHoldIndependentActiveStageDraft() {
        val a = journal()
        val b = journal()
        a.prepare(projectId, 4, template.id, stageId)
        b.prepare(projectId, 4, template.id, stageId)
        a.saveClaimed(projectId, 4, work("Active"))
        assertTrue(runCatching { b.holdClaimed(projectId, 4, template.id, stageId) }.isFailure)
        assertEquals(work("Active"), a.load(projectId, 4, template.id, stageId))
        assertTrue(b.heldPreviews(projectId, template.id, stageId).isEmpty())
    }

    @Test fun exportNeverReturnsActiveOrOtherOwnerRecords() {
        val a = journal()
        a.prepare(projectId, 4, template.id, stageId)
        a.saveClaimed(projectId, 4, work("Private stage notes"))
        assertNull(a.heldRawForExport(projectId, template.id, stageId, key))
        a.holdClaimed(projectId, 4, template.id, stageId)
        val selected = a.heldPreviews(projectId, template.id, stageId).single()
        assertNull(a.heldRawForExport("different-project", template.id, stageId, selected.sourceId))
        assertNull(a.heldRawForExport(projectId, "different-template", stageId, selected.sourceId))
        assertNull(a.heldRawForExport(projectId, template.id, "different-stage", selected.sourceId))
        assertEquals(1, a.heldCount(projectId, template.id, stageId))
    }

    @Test fun malformedHeldIdentityCannotBeExposedByPreviewOrExport() {
        val malformed = "held:$key:invalid-test"
        assertTrue(prefs.edit().putString(malformed, "unreadable").commit())
        val a = journal()
        assertEquals(1, a.heldCount(projectId, template.id, stageId))
        assertTrue(a.heldPreviews(projectId, template.id, stageId).isEmpty())
        assertNull(a.heldRawForExport(projectId, template.id, stageId, malformed))
        assertEquals("unreadable", prefs.getString(malformed, null))
    }
}
