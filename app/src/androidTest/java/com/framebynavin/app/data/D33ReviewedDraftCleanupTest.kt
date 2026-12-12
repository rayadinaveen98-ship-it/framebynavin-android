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
class D33ReviewedDraftCleanupTest {
    private val base = ApplicationProvider.getApplicationContext<Context>()
    private val prefix = "d33-delete-test-" + UUID.randomUUID() + "-"
    private val names = mutableSetOf<String>()
    private val app = object : ContextWrapper(base) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
            names.add(prefix + name)
            return base.getSharedPreferences(prefix + name, mode)
        }
    }
    private val editor = "creator_editor_drafts_v19"
    private val stage = "creator_stage_drafts_cw3"
    private val craft = "creator_output_craft_drafts_cw4"
    private val learning = "creator_output_learning_drafts_ux051e"
    private fun prefs(name: String) = app.getSharedPreferences(name, Context.MODE_PRIVATE)
    private fun put(name: String, key: String) {
        assertTrue(prefs(name).edit().putString(key, "unreadable retained bytes").commit())
    }
    private fun rejects(action: () -> Unit) {
        assertTrue(runCatching(action).exceptionOrNull() is CreatorWriteConflict)
    }

    @After fun cleanup() { names.forEach { base.deleteSharedPreferences(it) } }

    @Test fun purgeRemovesOnlyExactProjectPrimaryHeldAndMarkerKeys() {
        val id = "film"
        val other = "film:extra"
        fun entries(owner: String): List<Pair<String, String>> {
            val stageKey = "stage:${owner.length}:$owner:1:t:1:s"
            val outputKey = "cw4:${owner.length}:$owner:1:o"
            val learnKey = "learning:${owner.length}:$owner:1:o"
            return listOf(editor to "project:$owner", editor to "script:$owner", editor to "publish:$owner",
                editor to "held:project:$owner:owner-uuid", editor to "held:script:$owner:1234",
                editor to "mutation:project:$owner", editor to "mutation:script:$owner",
                stage to stageKey, stage to "held:$stageKey:conflict-uuid",
                stage to "mutation:$stageKey", craft to outputKey, learning to learnKey)
        }
        val deleted = entries(id)
        val retained = entries(other) + (editor to "unrelated-setting")
        (deleted + retained).forEach { (name, key) -> put(name, key) }
        val epoch = CreatorDataGate.generation(app)
        ReviewedProjectDraftCleanup.purge(app, setOf(id))
        ReviewedProjectDraftCleanup.purge(app, setOf(id))
        deleted.forEach { (name, key) -> assertFalse(prefs(name).contains(key)) }
        retained.forEach { (name, key) -> assertEquals("unreadable retained bytes", prefs(name).getString(key, null)) }
        assertEquals(epoch, CreatorDataGate.generation(app))
    }

    @Test fun allWorkspaceWritersRejectDeletedProjectWithoutInvalidatingUnrelatedEditors() {
        val id = "deleted"
        val other = "retained"
        val shared = CreatorEditorDraftStore(app)
        val stageStore = CreatorStageDraftStore(app)
        val craftStore = CreatorOutputCraftDraftStore(app)
        val learningStore = CreatorOutputLearningDraftStore(app)
        val plan = CreatorContentWorkspace(revision = 4, promise = "unfinished")
        val work = CreatorStageWork("template", "stage", notes = "unfinished")
        shared.prepareProjectJournal(id, 4)
        shared.saveClaimedProject(id, 4, plan)
        stageStore.prepare(id, 4, "template", "stage")
        stageStore.saveClaimed(id, 4, work)
        craftStore.save(id, "out", 4, CreatorOutputCraftDraft(hook = "unfinished"))
        learningStore.save(id, "out", 4, CreatorOutputLearningDraft(expectation = "unfinished"))
        ReviewedProjectDraftCleanup.purge(app, setOf(id))
        rejects { shared.saveClaimedProject(id, 4, plan) }
        rejects { shared.saveProject(id, 4, plan) }
        rejects { shared.prepareScriptJournal(id, 4, 1) }
        rejects { shared.savePublish(id, 4, emptyList()) }
        rejects { stageStore.saveClaimed(id, 4, work) }
        rejects { stageStore.save(id, 4, work) }
        rejects { craftStore.save(id, "out", 4, CreatorOutputCraftDraft()) }
        rejects { learningStore.save(id, "out", 4, CreatorOutputLearningDraft()) }
        rejects { CreatorEditorDraftStore(app).saveProject(id, 4, plan) }
        shared.saveProject(other, 4, plan)
        assertEquals(plan, shared.loadProject(other, 4))
        assertTrue(prefs(editor).all.keys.none { ReviewedProjectDraftCleanup.ownsKey(editor, it, id) })
        assertTrue(prefs(stage).all.keys.none { ReviewedProjectDraftCleanup.ownsKey(stage, it, id) })
        assertTrue(prefs(craft).all.keys.none { ReviewedProjectDraftCleanup.ownsKey(craft, it, id) })
        assertTrue(prefs(learning).all.keys.none { ReviewedProjectDraftCleanup.ownsKey(learning, it, id) })
    }

    @Test fun durableFenceSurvivesFailedCleanupAndReplayThenFreshRestoreEpochCanEdit() {
        val id = "restore-owner"
        val old = CreatorEditorDraftStore(app)
        val plan = CreatorContentWorkspace(revision = 4, promise = "old")
        old.saveProject(id, 4, plan)
        assertTrue(runCatching {
            CreatorDataGate.fenceReviewedDeletedDrafts(app, setOf(id)) { error("simulated cleanup failure") }
        }.isFailure)
        assertTrue(prefs(editor).contains("project:$id"))
        rejects { CreatorEditorDraftStore(app).saveProject(id, 4, plan) }
        ReviewedProjectDraftCleanup.purge(app, setOf(id))
        assertFalse(prefs(editor).contains("project:$id"))
        CreatorDataGate.invalidate(app)
        rejects { old.saveProject(id, 4, plan) }
        val restored = CreatorEditorDraftStore(app)
        val newPlan = plan.copy(promise = "restored")
        restored.saveProject(id, 4, newPlan)
        assertEquals(newPlan, restored.loadProject(id, 4))
    }
}
