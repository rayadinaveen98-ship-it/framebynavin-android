package com.framebynavin.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class D33PlanJournalTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val projectId = "d33-plan-test-" + UUID.randomUUID()
    private val key = "project:$projectId"
    private val prefs = context.getSharedPreferences("creator_editor_drafts_v19", Context.MODE_PRIVATE)
    private fun journal() = CreatorEditorDraftStore(context)
    private fun draft(revision: Long, promise: String) = CreatorContentWorkspace(
        revision = revision, promise = promise,
        checklist = listOf(CreatorChecklistItem(id = "task", title = "Prepare", status = CreatorChecklistStatus.SKIPPED)),
    )

    @After fun cleanTestRecords() {
        val edit = prefs.edit()
        prefs.all.keys.filter { it == key || it == "mutation:$key" || it.startsWith("held:$key:") }
            .forEach { edit.remove(it) }
        assertTrue(edit.commit())
    }

    @Test fun matchingClaimRecoversAndUpdatesExactBase() {
        val a = journal()
        assertNull(a.prepareProjectJournal(projectId, 4))
        a.saveClaimedProject(projectId, 4, draft(4, "First"))
        val b = journal()
        assertEquals(draft(4, "First"), b.prepareProjectJournal(projectId, 4))
        b.saveClaimedProject(projectId, 4, draft(4, "Second"))
        assertEquals(draft(4, "Second"), journal().loadProject(projectId, 4))
    }

    @Test fun competingClaimRetainsBothDraftsAndRejectsStaleClear() {
        val a = journal()
        val b = journal()
        a.prepareProjectJournal(projectId, 4)
        b.prepareProjectJournal(projectId, 4)
        a.saveClaimedProject(projectId, 4, draft(4, "First editor"))
        assertTrue(runCatching { b.saveClaimedProject(projectId, 4, draft(4, "Second editor")) }.isFailure)
        assertTrue(runCatching { b.clearClaimedProject(projectId, 4) }.isFailure)
        assertEquals(draft(4, "First editor"), journal().loadProject(projectId, 4))
        assertTrue(b.heldDrafts(projectId, "project").single().fields.any { it.value == "Second editor" })
    }

    @Test fun markerPreventsResurrectionAfterWriteAndClear() {
        val a = journal()
        val b = journal()
        a.prepareProjectJournal(projectId, 4)
        b.prepareProjectJournal(projectId, 4)
        a.saveClaimedProject(projectId, 4, draft(4, "First"))
        a.clearClaimedProject(projectId, 4)
        assertTrue(runCatching { b.saveClaimedProject(projectId, 4, draft(4, "Late")) }.isFailure)
        assertNull(journal().loadProject(projectId, 4))
        assertTrue(b.heldDrafts(projectId, "project").single().fields.any { it.value == "Late" })
    }

    @Test fun earlierBaseIsHeldAndNewerBaseCannotBeClaimedByStaleEditor() {
        val a = journal()
        a.prepareProjectJournal(projectId, 4)
        a.saveClaimedProject(projectId, 4, draft(4, "Earlier"))
        val earlierRaw = prefs.getString(key, null)
        val b = journal()
        assertNull(b.prepareProjectJournal(projectId, 5))
        assertEquals(earlierRaw, prefs.all.filterKeys { it.startsWith("held:$key:") }.values.single())
        b.saveClaimedProject(projectId, 5, draft(5, "Newer"))
        assertTrue(runCatching { journal().prepareProjectJournal(projectId, 4) }.isFailure)
        assertTrue(runCatching { a.clearClaimedProject(projectId, 4) }.isFailure)
        assertEquals(draft(5, "Newer"), journal().loadProject(projectId, 5))
    }

    @Test fun legacyWriterAdvancesClaimMarker() {
        val a = journal()
        a.prepareProjectJournal(projectId, 4)
        val legacy = journal()
        legacy.saveProject(projectId, 4, draft(4, "Legacy writer"))
        legacy.clearProject(projectId)
        assertTrue(runCatching { a.saveClaimedProject(projectId, 4, draft(4, "Stale")) }.isFailure)
        assertNull(journal().loadProject(projectId, 4))
    }

    @Test fun malformedEarlierRecordIsRetainedByteForByte() {
        val malformed = "not-json-" + UUID.randomUUID()
        assertTrue(prefs.edit().putString(key, malformed).commit())
        assertNull(journal().prepareProjectJournal(projectId, 4))
        assertNull(prefs.getString(key, null))
        assertEquals(malformed, prefs.all.filterKeys { it.startsWith("held:$key:") }.values.single())
    }

    @Test fun explicitHoldRetainsExactSubmittedBytesAndReleasesActiveDraft() {
        val a = journal()
        a.prepareProjectJournal(projectId, 4)
        a.saveClaimedProject(projectId, 4, draft(4, "Retain this"))
        val raw = prefs.getString(key, null)
        a.holdClaimedProject(projectId, 4)
        assertNull(journal().loadProject(projectId, 4))
        assertEquals(raw, prefs.all.filterKeys { it.startsWith("held:$key:") }.values.single())
        assertTrue(a.heldDrafts(projectId, "project").single().fields.any { it.value == "Retain this" })
    }

    @Test fun staleClaimCannotHoldIndependentActiveDraft() {
        val a = journal()
        val b = journal()
        a.prepareProjectJournal(projectId, 4)
        b.prepareProjectJournal(projectId, 4)
        a.saveClaimedProject(projectId, 4, draft(4, "Active"))
        assertTrue(runCatching { b.holdClaimedProject(projectId, 4) }.isFailure)
        assertEquals(draft(4, "Active"), journal().loadProject(projectId, 4))
        assertTrue(b.heldDrafts(projectId, "project").isEmpty())
    }
}
