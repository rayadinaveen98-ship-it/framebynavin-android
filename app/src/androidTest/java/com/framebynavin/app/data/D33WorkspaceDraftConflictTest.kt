package com.framebynavin.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class D33WorkspaceDraftConflictTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val id = "d33-conflict-" + UUID.randomUUID()
    private val generation = CreatorDataGate.generation(app)
    private val revision = 4L
    private val plan = WorkspaceDraftConflictPolicy.Editor(WorkspaceDraftConflictPolicy.Owner.PLAN)
    private val template = "template"
    private val stage = "stage-one"
    private fun stageKey(stageId: String) =
        "stage:${id.length}:$id:${template.length}:$template:${stageId.length}:$stageId"
    private fun outputKey(prefix: String, output: String) =
        "$prefix:${id.length}:$id:${output.length}:$output"
    private val sharedPrefs = "creator_editor_drafts_v19"
    private val stagePrefs = "creator_stage_drafts_cw3"
    private val outputPrefs = "creator_output_craft_drafts_cw4"
    private val learningPrefs = "creator_output_learning_drafts_ux051e"
    private val written = mutableListOf<Pair<String, String>>()
    private fun put(name: String, key: String, raw: String) {
        written.add(name to key)
        assertTrue(app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().putString(key, raw).commit())
    }
    private fun shared(base: Long = revision, epoch: Long = generation) = JSONObject()
        .put("projectId", id).put("version", 1).put("baseWorkspaceRevision", base)
        .put("restoreGeneration", epoch).put("payload", JSONObject())
        .put("studio", JSONObject()).put("baseStudioRevision", 1L)
        .put("deliverables", JSONArray())
    private fun scoped(base: Long = revision, epoch: Long = generation) = JSONObject()
        .put("projectId", id).put("revision", base).put("generation", epoch).put("payload", JSONObject())
    private fun conflicts(editor: WorkspaceDraftConflictPolicy.Editor = plan) =
        WorkspaceDraftConflictPolicy.conflicts(app, id, revision, generation, editor)

    @After fun cleanup() {
        written.forEach { (name, key) ->
            assertTrue(app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().remove(key).commit())
        }
    }

    @Test fun planChecksAllFiveOtherWorkspaceOwnersWithoutMutatingRecords() {
        put(sharedPrefs, "project:$id", shared().toString())
        put(sharedPrefs, "script:$id", shared().toString())
        put(sharedPrefs, "publish:$id", shared().toString())
        put(stagePrefs, stageKey(stage), scoped().put("templateId", template).put("stageId", stage).toString())
        put(outputPrefs, outputKey("cw4", "out"), scoped().put("outputId", "out").toString())
        put(learningPrefs, outputKey("learning", "out"), scoped().put("outputId", "out").toString())
        val before = written.associateWith { (name, key) ->
            app.getSharedPreferences(name, Context.MODE_PRIVATE).getString(key, null)
        }
        assertEquals(setOf(WorkspaceDraftConflictPolicy.Owner.SCRIPT, WorkspaceDraftConflictPolicy.Owner.PUBLISH,
            WorkspaceDraftConflictPolicy.Owner.STAGE, WorkspaceDraftConflictPolicy.Owner.OUTPUT,
            WorkspaceDraftConflictPolicy.Owner.LEARNING), conflicts().map { it.owner }.toSet())
        assertEquals(before, written.associateWith { (name, key) ->
            app.getSharedPreferences(name, Context.MODE_PRIVATE).getString(key, null)
        })
    }

    @Test fun stageExcludesOnlyItsExactOwnerAndChecksOtherStageAndPlan() {
        put(sharedPrefs, "project:$id", shared().toString())
        put(stagePrefs, stageKey(stage), scoped().put("templateId", template).put("stageId", stage).toString())
        val another = "stage-two"
        put(stagePrefs, stageKey(another), scoped().put("templateId", template).put("stageId", another).toString())
        val stageEditor = WorkspaceDraftConflictPolicy.Editor(WorkspaceDraftConflictPolicy.Owner.STAGE, template, stage)
        assertEquals(setOf(WorkspaceDraftConflictPolicy.Owner.PLAN, WorkspaceDraftConflictPolicy.Owner.STAGE),
            conflicts(stageEditor).map { it.owner }.toSet())
    }

    @Test fun earlierRevisionIsNotRebasedAndNewerRevisionBlocks() {
        put(sharedPrefs, "script:$id", shared(base = 3).toString())
        assertTrue(conflicts().isEmpty())
        put(sharedPrefs, "script:$id", shared(base = 5).toString())
        assertEquals("Newer draft record", conflicts().single().detail)
    }

    @Test fun malformedOrMismatchedJournalCannotBeMistakenForNoDraft() {
        put(sharedPrefs, "script:$id", "invalid-json")
        put(stagePrefs, stageKey(stage), scoped().put("templateId", template).put("stageId", "wrong").toString())
        assertEquals(setOf(WorkspaceDraftConflictPolicy.Owner.SCRIPT, WorkspaceDraftConflictPolicy.Owner.STAGE),
            conflicts().map { it.owner }.toSet())
    }

    @Test fun otherProjectsAndHeldRecordsDoNotBlockCurrentRevision() {
        put(sharedPrefs, "script:$id-other", shared().toString())
        put(stagePrefs, "held:" + stageKey(stage) + ":earlier", "retained")
        assertTrue(conflicts().isEmpty())
    }

    @Test fun blockerNamesOtherOwnerAndLeavesSubmittedDraftUntouched() {
        val own = shared().toString()
        put(sharedPrefs, "project:$id", own)
        put(sharedPrefs, "publish:$id", shared().toString())
        val current = CreatorTask(id = id, title = "Project", platform = "YouTube", contentType = "Long-form",
            dueLabel = "", workspace = CreatorContentWorkspace(revision = revision))
        val error = runCatching { WorkspaceDraftConflictPolicy.requireClear(app, current, generation, plan) }.exceptionOrNull()
        assertNotNull(error)
        assertTrue(error!!.message.orEmpty().contains("Publish Studio"))
        assertEquals(own, app.getSharedPreferences(sharedPrefs, Context.MODE_PRIVATE).getString("project:$id", null))
    }
}
