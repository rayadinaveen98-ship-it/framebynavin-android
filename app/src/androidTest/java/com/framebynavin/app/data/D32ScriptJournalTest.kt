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
class D32ScriptJournalTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val projectId = "d32-journal-test-" + UUID.randomUUID()
    private val journal = CreatorEditorDraftStore(context)
    private fun studio(revision: Long, text: String) = CreatorScriptStudio(
        projectId = projectId, revision = revision,
        beats = listOf(CreatorScriptBeat(id = "beat", label = "Section", narration = text)),
    )

    @After fun cleanOnlyTestRecords() {
        val prefs = context.getSharedPreferences("creator_editor_drafts_v19", Context.MODE_PRIVATE)
        val key = "script:$projectId"
        val edit = prefs.edit()
        prefs.all.keys.filter { it == key || it.startsWith("held:$key:") }.forEach { edit.remove(it) }
        assertTrue(edit.commit())
    }

    @Test fun matchingBaseRemainsRecoverableWithoutHolding() {
        val original = studio(2L, "Original unsaved writing")
        journal.saveScript(projectId, 4L, 2L, original)
        journal.prepareScriptJournal(projectId, 4L, 2L)
        assertEquals(original, journal.loadScript(projectId, 4L, 2L))
        assertTrue(journal.heldDrafts(projectId, "script").isEmpty())
    }

    @Test fun oldSameGenerationBaseIsHeldBeforeNewEditorOpens() {
        val old = studio(2L, "Earlier unsaved writing")
        journal.saveScript(projectId, 4L, 2L, old)
        journal.prepareScriptJournal(projectId, 5L, 3L)
        assertNull(journal.loadScript(projectId, 4L, 2L))
        assertNull(journal.loadScript(projectId, 5L, 3L))
        assertTrue(journal.hasHeldDraftForEditor(projectId, "script"))
        assertTrue(journal.heldDrafts(projectId, "script").single().fields.any { it.value == "Earlier unsaved writing" })
        val fresh = studio(3L, "New writing")
        journal.saveScript(projectId, 5L, 3L, fresh)
        assertEquals(fresh, journal.loadScript(projectId, 5L, 3L))
        assertEquals(1, journal.heldDrafts(projectId, "script").size)
    }

    @Test fun staleWriterCannotReplaceNewerBaseAndStaleCleanupCannotEraseIt() {
        val newer = studio(3L, "Newer writing")
        journal.saveScript(projectId, 5L, 3L, newer)
        assertTrue(runCatching { journal.saveScript(projectId, 4L, 2L, studio(2L, "Old")) }.isFailure)
        assertTrue(runCatching { journal.prepareScriptJournal(projectId, 4L, 2L) }.isFailure)
        journal.clearScript(projectId, 4L, 2L)
        assertEquals(newer, journal.loadScript(projectId, 5L, 3L))
        journal.clearScript(projectId, 5L, 3L)
        assertNull(journal.loadScript(projectId, 5L, 3L))
    }

    @Test fun directNewBaseWritePreservesPreviousRawJournal() {
        journal.saveScript(projectId, 4L, 2L, studio(2L, "Held wording"))
        journal.saveScript(projectId, 5L, 3L, studio(3L, "Current wording"))
        assertEquals("Current wording", journal.loadScript(projectId, 5L, 3L)?.compiledNarration())
        assertTrue(journal.heldDrafts(projectId, "script").single().fields.any { it.value == "Held wording" })
    }
}
