package com.framebynavin.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Tests the real sidecar and its persisted previous revision on clean CI only. */
@RunWith(AndroidJUnit4::class)
class V391DeletionRevisionSafetyDeviceTest {
    @Test fun cleanupRedactsOnlySelectedScriptsAndRefusesStaleEditorSave() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val tasks = TaskStore(app)
        check(tasks.load().isEmpty())
        val removed = CreatorTask(
            id = "v391-redact-script", title = "Remove synthetic project",
            platform = "YouTube", contentType = "Long-form", dueLabel = "Tomorrow",
        )
        val keep = removed.copy(id = "v391-keep-script", title = "Keep synthetic project")
        tasks.mutate { listOf(removed, keep) }
        val scripts = ScriptStudioStore(app)
        val epoch = CreatorDataGate.generation(app)
        val old = "CI_SELECTED_SCRIPT_PREVIOUS_7a4c"
        val latest = "CI_SELECTED_SCRIPT_CURRENT_7a4c"
        val unrelated = "CI_UNRELATED_SCRIPT_7a4c"
        val first = scripts.save(removed.id, 0L, epoch,
            CreatorScriptStudio(projectId = removed.id, creatorNotes = old))
        scripts.save(keep.id, 0L, epoch,
            CreatorScriptStudio(projectId = keep.id, creatorNotes = unrelated))
        val second = scripts.save(removed.id, first.revision, epoch,
            first.copy(creatorNotes = latest))

        // These ASCII fixture markers occur in the serialized preference strings.
        // Verify they are present before deletion so absence cannot be vacuous.
        val file = File(app.filesDir, "datastore/creator_script_studio_v19.preferences_pb")
        val before = file.readBytes().toString(Charsets.UTF_8)
        assertTrue(before.contains(old))
        assertTrue(before.contains(latest))
        assertTrue(before.contains(unrelated))

        val service = V391ReviewedCreatorDeletion(app)
        val selection = service.selection()
        val result = service.deleteReviewed(
            selection.copy(projects = selection.projects.filter { it.id == removed.id }), true,
        )
        assertEquals(1, result.removedCount)
        assertFalse(result.cleanupPending)
        val after = file.readBytes().toString(Charsets.UTF_8)
        assertFalse(after.contains(old))
        assertFalse(after.contains(latest))
        assertTrue(after.contains(unrelated))
        assertEquals(unrelated, scripts.load(keep.id).creatorNotes)
        assertTrue(runCatching {
            scripts.save(removed.id, 0L, epoch, second)
        }.isFailure)
        assertEquals(listOf(keep.id), tasks.load().map { it.id })
    }
}
