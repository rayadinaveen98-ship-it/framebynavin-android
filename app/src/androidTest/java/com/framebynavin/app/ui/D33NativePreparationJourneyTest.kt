package com.framebynavin.app.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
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

/** Actual ContentWorkspaceActivity on an opt-in disposable emulator. */
class D33NativePreparationJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun project(status: TaskStatus) = CreatorTask(
        id = "qa-prep-" + UUID.randomUUID(), title = "QA film preparation",
        platform = "YouTube", contentType = "Long-form", dueLabel = "Later", status = status,
        contentDna = CreatorContentDna(creatorModeId = "film_entertainment", archetypeId = "review",
            platform = "YouTube", deliveryFormat = "Long-form"),
        workspace = CreatorContentWorkspace(revision = 3L, promise = "Original QA intention",
            checklist = listOf(CreatorChecklistItem(id = "qa-task", title = "Review the footage")),
            references = listOf(CreatorProjectReference(id = "qa-ref", label = "QA reference",
                url = "https://example.org/source"))),
    )

    private fun await(node: SemanticsMatcher) {
        compose.waitUntil(12_000L) { compose.onAllNodes(node).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun click(node: SemanticsMatcher, scroll: Boolean = true) {
        await(node)
        val target = compose.onNode(node)
        if (scroll) target.performScrollTo()
        target.assertIsDisplayed().performClick()
    }

    private fun stored(id: String) = runBlocking { TaskStore(context).load().single { it.id == id } }

    private fun open(task: CreatorTask, action: (ActivityScenario<ContentWorkspaceActivity>) -> Unit) {
        val intent = Intent(context, ContentWorkspaceActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ContentWorkspaceActivity.EXTRA_PROJECT_ID, task.id)
        ActivityScenario.launch<ContentWorkspaceActivity>(intent).use { scenario ->
            click(hasTestTag("d33-preparation-entry"))
            await(hasTestTag("d33-preparation-desk"))
            action(scenario)
        }
    }

    @Test fun actualPreparationTaskSaveReturnsAndChangesOnlyChecklist() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(TaskStatus.WORKING)
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        open(task) {
            await(hasText("Original QA intention"))
            click(hasText("Tasks") and hasClickAction(), scroll = false)
            click(hasTestTag("d33-edit-tasks"))
            await(hasTestTag("d33-save-tasks"))
            click(hasText("Status: To do · change") and hasClickAction())
            click(hasTestTag("d33-save-tasks"), scroll = false)
            await(hasTestTag("d33-preparation-desk"))
            await(hasText("Saved project-wide tasks"))
            await(hasText("0 to do · 1 done · 0 skipped"))
        }
        val after = stored(task.id)
        assertEquals(before.workspace.revision + 1, after.workspace.revision)
        assertEquals(CreatorChecklistStatus.DONE, after.workspace.checklist.single().status)
        assertEquals(before.workspace.checklist.single().id, after.workspace.checklist.single().id)
        assertEquals(before.workspace, after.workspace.copy(revision = before.workspace.revision,
            checklist = before.workspace.checklist))
        assertEquals(before.workflowStageIndex, after.workflowStageIndex)
        assertEquals(before.publishedAtMillis, after.publishedAtMillis)
    }

    @Test fun preparationStageSaveReturnsToDeskWithoutAdvancingWorkflow() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(TaskStatus.WORKING).let { it.copy(
            contentDna = it.contentDna.copy(archetypeId = "analysis")) }
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val template = CreatorWorkflowEngine.templateFor(before)
        val key = ResearchDeskPolicy.StageKey(template.id, "structure")
        assertTrue(PreparationDeskPolicy.canEditStage(before, key))
        val notes = "QA exact preparation notes"
        open(task) { scenario ->
            click(hasTestTag("d33-edit-stage-structure"))
            await(hasTestTag("cw3-stage-desk"))
            await(hasText("PREPARATION DESK · STAGE WORK"))
            val field = compose.onNodeWithTag("cw3-stage-notes").performScrollTo().assertIsDisplayed()
            val compact = context.resources.configuration.fontScale >= 1.25f
            if (compact) {
                field.performTouchInput { click() }
                compose.waitUntil(8_000L) {
                    var shown = false
                    scenario.onActivity { activity ->
                        shown = ViewCompat.getRootWindowInsets(activity.window.decorView)
                            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
                    }
                    shown
                }
            }
            field.performTextReplacement(notes)
            field.assertTextContains(notes)
            val save = compose.onNodeWithTag("cw3-save-stage").assertIsDisplayed().assertIsEnabled()
            compose.waitForIdle()
            android.os.SystemClock.sleep(350)
            if (compact) scenario.onActivity { activity ->
                check(ViewCompat.getRootWindowInsets(activity.window.decorView)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) == true)
            }
            val folder = checkNotNull(context.getExternalFilesDir("studio-audit"))
            val file = File(folder, if (compact) "stage-work-ime.png" else "stage-work-final.png")
            val bitmap = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            save.performTouchInput { click() }
            await(hasTestTag("d33-preparation-desk"))
        }
        val after = stored(task.id)
        val work = checkNotNull(CreatorStageWorkPolicy.find(after.workspace, template.id, "structure"))
        assertEquals(notes, work.notes)
        assertEquals(before.workspace.revision + 1, after.workspace.revision)
        assertEquals(before.workspace, after.workspace.copy(revision = before.workspace.revision,
            stageWork = before.workspace.stageWork))
        assertEquals(before.workflowStageIndex, after.workflowStageIndex)
        assertEquals(before.publishedAtMillis, after.publishedAtMillis)
    }

    @Test fun dirtyTaskEditorRecoversAfterRecreationAndSavesExactlyOnce() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(TaskStatus.WORKING)
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val drafts = CreatorEditorDraftStore(context)
        open(task) { scenario ->
            click(hasText("Tasks") and hasClickAction(), scroll = false)
            click(hasTestTag("d33-edit-tasks"))
            await(hasTestTag("d33-save-tasks"))
            click(hasText("Status: To do · change") and hasClickAction())
            compose.waitUntil(15_000L) {
                drafts.loadProject(task.id, before.workspace.revision)?.checklist
                    ?.singleOrNull()?.status == CreatorChecklistStatus.DONE
            }
            assertEquals(before.workspace, stored(task.id).workspace)
            scenario.recreate()
            await(hasTestTag("d33-save-tasks"))
            await(hasText("Status: Done · change"))
            click(hasTestTag("d33-save-tasks"), scroll = false)
            await(hasTestTag("d33-preparation-desk"))
            await(hasText("0 to do · 1 done · 0 skipped"))
        }
        val after = stored(task.id)
        assertEquals(before.workspace.revision + 1, after.workspace.revision)
        assertEquals(CreatorChecklistStatus.DONE, after.workspace.checklist.single().status)
        assertEquals(before.workspace, after.workspace.copy(revision = before.workspace.revision,
            checklist = before.workspace.checklist))
        assertEquals(before.workflowStageIndex, after.workflowStageIndex)
        assertNull(drafts.loadProject(task.id, before.workspace.revision))
    }

    @Test fun dirtyPreparationStageRecoversExactOwnerAfterRecreation() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(TaskStatus.WORKING).let { it.copy(
            contentDna = it.contentDna.copy(archetypeId = "analysis")) }
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val template = CreatorWorkflowEngine.templateFor(before)
        val drafts = CreatorStageDraftStore(context)
        val notes = "QA recovered preparation notes"
        open(task) { scenario ->
            click(hasTestTag("d33-edit-stage-structure"))
            await(hasTestTag("cw3-stage-desk"))
            compose.onNodeWithTag("cw3-stage-notes").performScrollTo().performTextReplacement(notes)
            compose.waitUntil(15_000L) {
                drafts.load(task.id, before.workspace.revision, template.id, "structure")?.notes == notes
            }
            assertEquals(before.workspace, stored(task.id).workspace)
            scenario.recreate()
            await(hasTestTag("cw3-stage-desk"))
            await(hasText("PREPARATION DESK · STAGE WORK"))
            compose.onNodeWithTag("cw3-stage-notes").assertTextContains(notes)
            click(hasTestTag("cw3-save-stage"), scroll = false)
            await(hasTestTag("d33-preparation-desk"))
        }
        val after = stored(task.id)
        assertEquals(notes, checkNotNull(CreatorStageWorkPolicy.find(after.workspace, template.id, "structure")).notes)
        assertEquals(before.workspace.revision + 1, after.workspace.revision)
        assertEquals(before.workspace, after.workspace.copy(revision = before.workspace.revision,
            stageWork = before.workspace.stageWork))
        assertEquals(before.workflowStageIndex, after.workflowStageIndex)
        assertNull(drafts.load(task.id, before.workspace.revision, template.id, "structure"))
    }

    @Test fun materialsSearchAndSelectedSectionSurviveRecreationWithoutWrites() {
        HardeningTestEnvironment.requireCiEmulator()
        val seed = project(TaskStatus.WORKING)
        val task = seed.copy(workspace = seed.workspace.copy(references = seed.workspace.references +
            CreatorProjectReference(id = "unsafe", label = "Unsafe sample", url = "javascript:alert(1)")))
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        open(task) { scenario ->
            click(hasText("Materials") and hasClickAction(), scroll = false)
            await(hasText("QA reference"))
            await(hasText("Unsafe sample"))
            compose.onAllNodes(hasText("OPEN SOURCE")).assertCountEquals(1)
            compose.onNodeWithTag("d33-material-search").performTextReplacement("Unsafe")
            await(hasText("Unsafe sample"))
            compose.onNodeWithText("QA reference").assertDoesNotExist()
            compose.onNodeWithText("OPEN SOURCE").assertDoesNotExist()
            scenario.recreate()
            await(hasTestTag("d33-preparation-desk"))
            await(hasTestTag("d33-material-search"))
            compose.onNodeWithTag("d33-material-search").assertTextContains("Unsafe")
            await(hasText("Unsafe sample"))
            compose.onNodeWithText("QA reference").assertDoesNotExist()
            compose.onNodeWithText("OPEN SOURCE").assertDoesNotExist()
        }
        assertEquals(before.workspace, stored(task.id).workspace)
        assertEquals(before.workflowStageIndex, stored(task.id).workflowStageIndex)
    }

    @Test fun taskDiscardAndNoOpSavePreserveCanonicalWorkspace() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(TaskStatus.WORKING)
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val drafts = CreatorEditorDraftStore(context)
        open(task) {
            click(hasText("Tasks") and hasClickAction(), scroll = false)
            click(hasTestTag("d33-edit-tasks"))
            await(hasTestTag("d33-save-tasks"))
            click(hasText("Status: To do · change") and hasClickAction())
            compose.waitUntil(15_000L) {
                drafts.loadProject(task.id, before.workspace.revision)?.checklist
                    ?.singleOrNull()?.status == CreatorChecklistStatus.DONE
            }
            click(hasContentDescription("Close") and hasClickAction(), scroll = false)
            click(hasText("KEEP EDITING") and hasClickAction(), scroll = false)
            await(hasText("Status: Done · change"))
            click(hasContentDescription("Close") and hasClickAction(), scroll = false)
            click(hasText("DISCARD & CLOSE") and hasClickAction(), scroll = false)
            await(hasTestTag("d33-preparation-desk"))
            await(hasText("1 to do · 0 done · 0 skipped"))
            assertEquals(before.workspace, stored(task.id).workspace)
            assertNull(drafts.loadProject(task.id, before.workspace.revision))
            click(hasTestTag("d33-edit-tasks"))
            click(hasTestTag("d33-save-tasks"), scroll = false)
            await(hasTestTag("d33-preparation-desk"))
            await(hasText("1 to do · 0 done · 0 skipped"))
        }
        assertEquals(before.workspace, stored(task.id).workspace)
        assertEquals(before.workflowStageIndex, stored(task.id).workflowStageIndex)
        assertNull(drafts.loadProject(task.id, before.workspace.revision))
    }

    @Test fun stageConflictRetainsBothDraftsAndEarlierStageReviewIsNonDestructive() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(TaskStatus.WORKING).let { it.copy(
            contentDna = it.contentDna.copy(archetypeId = "analysis")) }
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val template = CreatorWorkflowEngine.templateFor(before)
        val plan = CreatorEditorDraftStore(context)
        val stage = CreatorStageDraftStore(context)
        val independent = before.workspace.copy(promise = "Independent Plan draft")
        val notes = "QA retained conflicting stage notes"
        plan.saveProject(task.id, before.workspace.revision, independent)
        open(task) {
            click(hasTestTag("d33-edit-stage-structure"))
            await(hasTestTag("cw3-stage-desk"))
            compose.onNodeWithTag("cw3-stage-notes").performScrollTo().performTextReplacement(notes)
            click(hasTestTag("cw3-save-stage"), scroll = false)
            await(hasText("Review other unsaved work"))
            await(hasText("Plan & Produce · Pending draft at this project revision"))
            assertEquals(before.workspace, stored(task.id).workspace)
            assertEquals(independent, plan.loadProject(task.id, before.workspace.revision))
            assertEquals(notes, stage.load(task.id, before.workspace.revision, template.id, "structure")?.notes)
            click(hasText("MOVE TO EARLIER DRAFTS & CLOSE") and hasClickAction(), scroll = false)
            await(hasTestTag("d33-preparation-entry"))
            assertNull(stage.load(task.id, before.workspace.revision, template.id, "structure"))
            val held = stage.heldPreviews(task.id, template.id, "structure").single { it.work?.notes == notes }
            val raw = checkNotNull(stage.heldRawForExport(task.id, template.id, "structure", held.sourceId))
            click(hasTestTag("d33-preparation-entry"))
            click(hasTestTag("d33-edit-stage-structure"))
            await(hasTestTag("cw3-stage-desk"))
            click(hasTestTag("d33-review-earlier-stage"))
            await(hasText(notes))
            compose.onNodeWithText("EXPORT ORIGINAL JSON").assertExists()
            click(hasText("CLOSE") and hasClickAction(), scroll = false)
            assertEquals(raw, stage.heldRawForExport(task.id, template.id, "structure", held.sourceId))
        }
        assertEquals(before.workspace, stored(task.id).workspace)
        assertEquals(independent, plan.loadProject(task.id, before.workspace.revision))
        assertTrue(stage.heldPreviews(task.id, template.id, "structure").any { it.work?.notes == notes })
    }

    @Test fun closedPreparationReaderShowsTasksAndMaterialsWithoutEditorOrMutation() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(TaskStatus.DONE)
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val prefs = context.getSharedPreferences("creator_editor_drafts_v19", 0)
        val journalBefore = prefs.all.toMap()
        open(task) { scenario ->
            await(hasText("Read only · closed project"))
            compose.onAllNodes(hasText("OPEN PREPARATION STAGE")).assertCountEquals(0)
            click(hasText("Tasks") and hasClickAction(), scroll = false)
            await(hasText("Review the footage"))
            compose.onNodeWithTag("d33-edit-tasks").assertDoesNotExist()
            click(hasText("Materials") and hasClickAction(), scroll = false)
            await(hasText("QA reference"))
            compose.onNodeWithText("OPEN SOURCE").assertExists()
            scenario.recreate()
            await(hasTestTag("d33-preparation-desk"))
            await(hasText("Read only · closed project"))
            compose.onNodeWithTag("d33-edit-tasks").assertDoesNotExist()
        }
        assertEquals(before.workspace, stored(task.id).workspace)
        assertEquals(before.workflowStageIndex, stored(task.id).workflowStageIndex)
        assertEquals(journalBefore, prefs.all.toMap())
    }
}
