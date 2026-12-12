package com.framebynavin.app.ui

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID

/** Real ContentWorkspaceActivity journeys on a disposable emulator. */
class PublishNativeJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun project(status: TaskStatus = TaskStatus.WORKING): CreatorTask =
        CreatorTask(id = "qa-publish-native-" + UUID.randomUUID(), title = "QA publishing",
            platform = "YouTube", contentType = "Long video", dueLabel = "Later", status = status,
            workspace = CreatorContentWorkspace(revision = 3L, promise = "Original project promise",
                references = listOf(CreatorProjectReference(id = "qa-ref", label = "QA source",
                    url = "https://example.org/source")),
                deliverables = listOf(CreatorPublishWorkflow.ensureGate(CreatorDeliverable(
                    id = "qa-output", platform = "YouTube", format = "Long video",
                    title = "QA original title", description = "QA original caption")))))

    private fun stored(id: String) = runBlocking { TaskStore(context).load().single { it.id == id } }

    private fun await(node: SemanticsMatcher) {
        compose.waitUntil(12_000L) { compose.onAllNodes(node).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun click(node: SemanticsMatcher, scroll: Boolean = true) {
        await(node)
        val target = compose.onNode(node)
        if (scroll) target.performScrollTo()
        target.performClick()
    }

    private fun open(task: CreatorTask, block: (ActivityScenario<ContentWorkspaceActivity>) -> Unit) {
        val intent = Intent(context, ContentWorkspaceActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ContentWorkspaceActivity.EXTRA_PROJECT_ID, task.id)
        ActivityScenario.launch<ContentWorkspaceActivity>(intent).use { scenario ->
            await(hasText("WORKING STUDIO"))
            click(hasText("Publish") and hasClickAction())
            block(scenario)
        }
    }

    private fun replaceCaption(original: String, edited: String) {
        val target = hasText(original) and hasSetTextAction()
        await(target)
        compose.onNode(target).performScrollTo().performTextReplacement(edited)
    }

    @Test fun dirtyPublishDraftRecoversAndSaveChangesOnlyOutputRecords() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project()
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val caption = "Recovered QA caption"
        val drafts = CreatorEditorDraftStore(context)
        open(task) { scenario ->
            await(hasTestTag("publish-save-details"))
            replaceCaption("QA original caption", caption)
            compose.waitUntil(15_000L) {
                drafts.loadPublish(task.id, before.workspace.revision)?.singleOrNull()?.description == caption
            }
            assertEquals(before.workspace, stored(task.id).workspace)
            scenario.recreate()
            await(hasText("Your unsaved publishing details were recovered"))
            await(hasText(caption) and hasSetTextAction())
            click(hasTestTag("publish-save-details"), scroll = false)
            await(hasText("WORKING STUDIO"))
        }
        val after = stored(task.id)
        assertEquals(caption, after.workspace.deliverables.single().description)
        assertEquals(before.workspace.revision + 1, after.workspace.revision)
        assertEquals(before.workspace, after.workspace.copy(revision = before.workspace.revision,
            deliverables = before.workspace.deliverables))
        assertEquals(before.workflowStageIndex, after.workflowStageIndex)
        assertEquals(before.publishedAtMillis, after.publishedAtMillis)
        assertNull(drafts.loadPublish(task.id, before.workspace.revision))
    }

    @Test fun skippedPublishReaderNeverOpensOrClearsExistingDraft() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(TaskStatus.SKIPPED)
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val prefs = context.getSharedPreferences("creator_editor_drafts_v19", 0)
        val key = "publish:" + task.id
        CreatorEditorDraftStore(context).savePublish(task.id, before.workspace.revision,
            before.workspace.deliverables.map { it.copy(description = "Retained earlier caption") })
        val raw = prefs.getString(key, null)
        open(task) { scenario ->
            await(hasTestTag("publish-saved-reader"))
            await(hasText("QA original caption"))
            compose.onNodeWithTag("publish-save-details").assertDoesNotExist()
            compose.onNodeWithText("Retained earlier caption").assertDoesNotExist()
            scenario.recreate()
            await(hasTestTag("publish-saved-reader"))
            compose.onNodeWithTag("publish-save-details").assertDoesNotExist()
            click(hasContentDescription("Close") and hasClickAction(), scroll = false)
            await(hasText("WORKING STUDIO"))
        }
        assertEquals(raw, prefs.getString(key, null))
        assertEquals(before.workspace, stored(task.id).workspace)
    }

    @Test fun skippedLearningReaderClosesWithoutClearingRetainedReflection() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(TaskStatus.SKIPPED)
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val output = before.workspace.deliverables.single()
        val draft = CreatorOutputLearningDraft(expectation = "Retain unpublished reflection")
        val journal = CreatorOutputLearningDraftStore(context)
        journal.save(task.id, output.id, before.workspace.revision, draft)
        val intent = Intent(context, ContentWorkspaceActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ContentWorkspaceActivity.EXTRA_PROJECT_ID, task.id)
        ActivityScenario.launch<ContentWorkspaceActivity>(intent).use {
            await(hasText("WORKING STUDIO"))
            click(hasTestTag("ux051d-open-output-learning"))
            await(hasTestTag("ux051d-output-learning"))
            compose.onNodeWithTag("ux051d-save-learning").assertDoesNotExist()
            click(hasContentDescription("Back to workspace") and hasClickAction(), scroll = false)
            click(hasText("DISCARD & CLOSE") and hasClickAction(), scroll = false)
            await(hasText("WORKING STUDIO"))
        }
        assertEquals(draft, journal.load(task.id, output.id, before.workspace.revision))
        assertEquals(before.workspace, stored(task.id).workspace)
    }

    @Test fun publishConflictBlocksCanonicalWriteAndExplicitHoldKeepsBothDrafts() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project()
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val drafts = CreatorEditorDraftStore(context)
        val plan = before.workspace.copy(promise = "Independent Plan draft")
        drafts.saveProject(task.id, before.workspace.revision, plan)
        val caption = "QA blocked caption"
        open(task) {
            await(hasTestTag("publish-save-details"))
            replaceCaption("QA original caption", caption)
            click(hasTestTag("publish-save-details"), scroll = false)
            await(hasText("Review other unsaved work"))
            await(hasText("Plan & Produce · Pending draft at this project revision"))
            assertEquals(before.workspace, stored(task.id).workspace)
            assertEquals(plan, drafts.loadProject(task.id, before.workspace.revision))
            assertEquals(caption, drafts.loadPublish(task.id, before.workspace.revision)?.single()?.description)
            click(hasText("MOVE TO EARLIER DRAFTS & CLOSE") and hasClickAction(), scroll = false)
            await(hasText("WORKING STUDIO"))
        }
        assertEquals(before.workspace, stored(task.id).workspace)
        assertEquals(plan, drafts.loadProject(task.id, before.workspace.revision))
        assertNull(drafts.loadPublish(task.id, before.workspace.revision))
        assertTrue(drafts.heldDrafts(task.id, "publish").any { entry -> entry.fields.any { it.value == caption } })
    }
}
