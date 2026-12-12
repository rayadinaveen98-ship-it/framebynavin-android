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
class D33PlanSessionTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val projectId = "d33-session-test-" + UUID.randomUUID()
    private val key = "project:$projectId"
    private val prefs = context.getSharedPreferences("creator_editor_drafts_v19", Context.MODE_PRIVATE)
    private val canonical = CreatorContentWorkspace(revision = 4, promise = "Saved")
    private val task = CreatorTask(id = projectId, title = "Plan", platform = "YouTube",
        contentType = "Long-form", dueLabel = "", workspace = canonical)
    private fun open(project: CreatorTask = task) =
        PlanEditorSession.open(context, project, CreatorDataGate.generation(context))
    private fun draft(text: String) = canonical.copy(promise = text)

    @After fun cleanTestRecords() {
        val edit = prefs.edit()
        prefs.all.keys.filter { it == key || it == "mutation:$key" || it.startsWith("held:$key:") }
            .forEach { edit.remove(it) }
        assertTrue(edit.commit())
    }

    @Test fun successfulDiscardFencesLateAutosave() = runBlocking {
        val session = open()
        assertTrue(session.autosave(draft("Earlier"), canonical))
        session.finish { session.journal.clearClaimedProject(projectId, 4) }
        assertFalse(session.autosave(draft("Late"), canonical))
        assertNull(CreatorEditorDraftStore(context).loadProject(projectId, 4))
    }

    @Test fun failedFinishRetainsSubmittedDraftAndAllowsRetry() = runBlocking {
        val session = open()
        val submitted = draft("Submitted")
        assertTrue(runCatching {
            session.finish {
                session.journal.saveClaimedProject(projectId, 4, submitted)
                error("Simulated canonical write failure")
            }
        }.isFailure)
        assertEquals(submitted, CreatorEditorDraftStore(context).loadProject(projectId, 4))
        val retry = draft("Retry")
        assertTrue(session.autosave(retry, canonical))
        assertEquals(retry, CreatorEditorDraftStore(context).loadProject(projectId, 4))
        session.finish { session.journal.clearClaimedProject(projectId, 4) }
        assertFalse(session.autosave(retry, canonical))
    }

    @Test fun cleanAutosaveDoesNotInvalidateIndependentEmptyClaim() = runBlocking {
        val a = open()
        val b = open()
        assertTrue(a.autosave(canonical, canonical))
        assertTrue(b.autosave(draft("Other editor"), canonical))
        assertTrue(runCatching {
            a.finish { a.journal.clearClaimedProject(projectId, 4) }
        }.isFailure)
        assertEquals(draft("Other editor"), CreatorEditorDraftStore(context).loadProject(projectId, 4))
    }

    @Test fun reopenRecoversSameBaseAndClosedProjectCannotClaim() = runBlocking {
        val first = open()
        assertTrue(first.autosave(draft("Unsaved"), canonical))
        val raw = prefs.getString(key, null)
        assertTrue(runCatching { open(task.copy(status = TaskStatus.DONE)) }.isFailure)
        assertEquals(raw, prefs.getString(key, null))
        assertEquals(draft("Unsaved"), open().recovered)
    }
}
