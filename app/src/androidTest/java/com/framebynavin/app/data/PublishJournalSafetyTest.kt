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
class PublishJournalSafetyTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val projectId = "qa-publish-" + UUID.randomUUID()
    private val key = "publish:$projectId"
    private val prefs = context.getSharedPreferences("creator_editor_drafts_v19", Context.MODE_PRIVATE)
    private fun journal() = CreatorEditorDraftStore(context)
    private fun outputs(description: String) = listOf(CreatorDeliverable(
        id = "out", platform = "YouTube", format = "Long video",
        title = "QA title", description = description,
    ))

    @After fun cleanTestRecords() {
        val edit = prefs.edit()
        prefs.all.keys.filter { it == key || it == "mutation:$key" || it.startsWith("held:$key:") }
            .forEach { edit.remove(it) }
        assertTrue(edit.commit())
    }

    @Test fun sameBaseClaimRecoversAndIndependentStaleSavePreservesBoth() {
        val a = journal()
        val b = journal()
        assertNull(a.preparePublishJournal(projectId, 4))
        assertNull(b.preparePublishJournal(projectId, 4))
        a.saveClaimedPublish(projectId, 4, outputs("Winner"))
        assertTrue(runCatching { b.saveClaimedPublish(projectId, 4, outputs("Contender")) }.isFailure)
        assertTrue(runCatching { b.clearClaimedPublish(projectId, 4) }.isFailure)
        assertEquals(outputs("Winner"), journal().preparePublishJournal(projectId, 4))
        assertTrue(b.heldDrafts(projectId, "publish").single().fields.any { it.value == "Contender" })
    }

    @Test fun writeThenClearDoesNotAllowLateWriterResurrection() {
        val a = journal()
        val b = journal()
        a.preparePublishJournal(projectId, 4)
        b.preparePublishJournal(projectId, 4)
        a.saveClaimedPublish(projectId, 4, outputs("First"))
        a.clearClaimedPublish(projectId, 4)
        assertTrue(runCatching { b.saveClaimedPublish(projectId, 4, outputs("Late")) }.isFailure)
        assertNull(journal().loadPublish(projectId, 4))
        assertTrue(b.heldDrafts(projectId, "publish").single().fields.any { it.value == "Late" })
    }

    @Test fun earlierBaseIsRetainedAndNewerBaseCannotBeClaimedByStaleEditor() {
        val a = journal()
        a.preparePublishJournal(projectId, 4)
        a.saveClaimedPublish(projectId, 4, outputs("Earlier"))
        val raw = prefs.getString(key, null)
        val b = journal()
        assertNull(b.preparePublishJournal(projectId, 5))
        assertEquals(raw, prefs.all.filterKeys { it.startsWith("held:$key:") }.values.single())
        b.saveClaimedPublish(projectId, 5, outputs("Newer"))
        assertTrue(runCatching { journal().preparePublishJournal(projectId, 4) }.isFailure)
        assertTrue(runCatching { a.clearClaimedPublish(projectId, 4) }.isFailure)
        assertEquals(outputs("Newer"), journal().loadPublish(projectId, 5))
    }

    @Test fun explicitHoldPreservesExactBytesAndReleasesActiveClaim() {
        val a = journal()
        a.preparePublishJournal(projectId, 4)
        a.saveClaimedPublish(projectId, 4, outputs("Retain"))
        val raw = prefs.getString(key, null)
        a.holdClaimedPublish(projectId, 4)
        assertNull(journal().loadPublish(projectId, 4))
        assertEquals(raw, prefs.all.filterKeys { it.startsWith("held:$key:") }.values.single())
    }

    @Test fun legacyWriteThenClearAdvancesMutationMarker() {
        val a = journal()
        a.preparePublishJournal(projectId, 4)
        val legacy = journal()
        legacy.savePublish(projectId, 4, outputs("Legacy"))
        legacy.clearPublish(projectId)
        assertTrue(runCatching { a.saveClaimedPublish(projectId, 4, outputs("Stale")) }.isFailure)
        assertNull(journal().loadPublish(projectId, 4))
    }

    @Test fun malformedNestedRecordIsHeldInsteadOfSilentlyDropped() {
        val a = journal()
        a.savePublish(projectId, 4, outputs("Preserve"))
        val root = org.json.JSONObject(checkNotNull(prefs.getString(key, null)))
        root.getJSONArray("deliverables").getJSONObject(0).getJSONArray("publicationHistory")
            .put(org.json.JSONObject().put("note", "Missing event identity"))
        val raw = root.toString()
        assertTrue(prefs.edit().putString(key, raw).commit())
        assertNull(journal().preparePublishJournal(projectId, 4))
        assertEquals(raw, prefs.all.filterKeys { it.startsWith("held:$key:") }.values.single())
    }

    @Test fun sessionFinishFencesLateAutosaveAndFailureKeepsEditorOpen() = runBlocking {
        val task = CreatorTask(id = projectId, title = "QA", platform = "YouTube",
            contentType = "Long video", dueLabel = "Later", status = TaskStatus.WORKING,
            workspace = CreatorContentWorkspace(revision = 4, deliverables = outputs("Canonical")))
        val session = PublishEditorSession.open(context, task, CreatorDataGate.generation(context))
        assertTrue(session.autosave(outputs("Draft"), task.workspace.deliverables))
        assertTrue(runCatching { session.finish { error("Simulated failed commit") } }.isFailure)
        assertTrue(session.autosave(outputs("Retry"), task.workspace.deliverables))
        session.finish { session.journal.clearClaimedPublish(projectId, 4) }
        assertFalse(session.autosave(outputs("Late"), task.workspace.deliverables))
        assertNull(journal().loadPublish(projectId, 4))
    }
}
