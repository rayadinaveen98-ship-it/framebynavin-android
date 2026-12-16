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

class OutputWorkspaceNativeJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun project(published: Boolean = false): CreatorTask {
        val output = CreatorPublishWorkflow.ensureGate(CreatorDeliverable(
            id = "out", platform = "YouTube", format = "Long video", title = "QA output",
            status = if (published) CreatorDeliverableStatus.PUBLISHED else CreatorDeliverableStatus.PLANNED,
            publishedAtMillis = if (published) 2000L else 0L,
            publicationHistory = if (published) listOf(CreatorPublicationEvent(
                atMillis = 2000L, titleSnapshot = "QA output")) else emptyList(),
        ))
        return CreatorTask(id = "qa-output-native-" + UUID.randomUUID(), title = "QA output project",
            platform = "YouTube", contentType = "Long video", dueLabel = "Later",
            status = TaskStatus.WORKING, publishedAtMillis = output.publishedAtMillis,
            workspace = CreatorContentWorkspace(revision = 3L, promise = "Original promise",
                deliverables = listOf(output)))
    }
    private fun stored(id: String) = runBlocking { TaskStore(context).load().single { it.id == id } }
    private fun await(node: SemanticsMatcher) {
        compose.waitUntil(15_000L) { compose.onAllNodes(node).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun click(tag: String) {
        await(hasTestTag(tag))
        compose.onNodeWithTag(tag).performScrollTo().performClick()
    }
    private fun open(task: CreatorTask, tag: String, block: (ActivityScenario<ContentWorkspaceActivity>) -> Unit) {
        val intent = Intent(context, ContentWorkspaceActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ContentWorkspaceActivity.EXTRA_PROJECT_ID, task.id)
        ActivityScenario.launch<ContentWorkspaceActivity>(intent).use { scenario ->
            await(hasText("WORKING STUDIO"))
            click(tag)
            block(scenario)
        }
    }

    @Test fun cutSaveRecoversExactDraftAndChangesOnlyEditVersions() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project()
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val drafts = CreatorOutputCraftDraftStore(context)
        val label = "QA recovered rough cut"
        open(task, "cw4-output-craft-entry") { scenario ->
            await(hasTestTag("cw4-new-cut-label"))
            compose.onNodeWithTag("cw4-save-cut").assertIsDisplayed().assertIsNotEnabled()
            compose.onNodeWithTag("cw4-new-cut-label").performScrollTo().performTextReplacement(label)
            compose.waitUntil(15_000L) { drafts.load(task.id, "out", before.workspace.revision)?.versionLabel == label }
            assertEquals(before.workspace, stored(task.id).workspace)
            scenario.recreate()
            await(hasTestTag("cw4-new-cut-label"))
            compose.onNodeWithTag("cw4-new-cut-label").assertTextContains(label)
            compose.onNodeWithTag("cw4-save-cut").assertIsDisplayed().assertIsEnabled().performClick()
            compose.waitUntil(15_000L) { stored(task.id).workspace.revision == before.workspace.revision + 1L }
            await(hasText(label))
        }
        val after = stored(task.id)
        assertEquals(label, after.workspace.editVersions.single().label)
        assertEquals(before.workspace, after.workspace.copy(revision = before.workspace.revision,
            editVersions = before.workspace.editVersions))
        assertEquals(before.workflowStageIndex, after.workflowStageIndex)
        assertNull(drafts.load(task.id, "out", before.workspace.revision))
    }

    @Test fun derivativeFooterSavesOnlySelectedOutputScript() {
        HardeningTestEnvironment.requireCiEmulator()
        val base = project()
        val derivative = CreatorPublishWorkflow.ensureGate(CreatorDeliverable(
            id = "short", platform = "Instagram", format = "Reel", title = "QA derivative",
            parentDeliverableId = "out", status = CreatorDeliverableStatus.PLANNED,
        ))
        val task = base.copy(workspace = base.workspace.copy(
            deliverables = base.workspace.deliverables + derivative))
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val narration = "QA independent derivative narration"
        open(task, "cw4-output-craft-entry") { scenario ->
            fun capture(name: String) {
                val folder = checkNotNull(context.getExternalFilesDir("studio-audit"))
                val bitmap = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
                File(folder, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            }
            try {
                await(hasText("Instagram · Reel"))
                compose.onNodeWithText("Instagram · Reel").performScrollTo().assertIsDisplayed().performTouchInput { click() }
                await(hasTestTag("cw4-narration"))
                val field = compose.onNodeWithTag("cw4-narration").performScrollTo().assertIsDisplayed()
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
                field.performTextReplacement(narration)
                field.assertTextContains(narration)
                await(hasTestTag("cw4-save-script"))
                val footer = compose.onNodeWithTag("cw4-save-script").assertIsDisplayed().assertIsEnabled()
                compose.onNodeWithTag("cw4-save-cut").assertDoesNotExist()
                assertEquals(before.workspace, stored(task.id).workspace)
                if (compact) {
                    compose.waitForIdle()
                    android.os.SystemClock.sleep(350)
                    capture("derivative-footer-ime")
                }
                footer.performTouchInput { click() }
                compose.waitUntil(15_000L) { stored(task.id).workspace.revision == before.workspace.revision + 1L }
            } catch (failure: Throwable) {
                runCatching { capture("derivative-footer-failure") }
                throw failure
            }
        }
        val after = stored(task.id)
        assertEquals(narration, after.workspace.outputScripts.single { it.deliverableId == "short" }.narration)
        assertEquals(before.workspace, after.workspace.copy(revision = before.workspace.revision,
            outputScripts = before.workspace.outputScripts))
        assertEquals(before.workflowStageIndex, after.workflowStageIndex)
    }

    @Test fun learningConflictRetainsSubmittedReflectionAndEarlierReviewIsNonDestructive() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(published = true)
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val plan = before.workspace.copy(promise = "Independent plan")
        val drafts = CreatorEditorDraftStore(context)
        drafts.saveProject(task.id, before.workspace.revision, plan)
        val reflection = "QA independent reflection"
        val learning = CreatorOutputLearningDraftStore(context)
        open(task, "ux051d-open-output-learning") {
            await(hasTestTag("ux051d-output-learning"))
            val lazy = compose.onNodeWithTag("ux051d-output-learning")
            lazy.performScrollToNode(hasTestTag("ux051d-field-expected-outcome"))
            compose.onNodeWithTag("ux051d-field-expected-outcome").performTextReplacement(reflection)
            val live = stored(task.id)
            assertEquals("Project revision must match seeded Plan draft", before.workspace.revision, live.workspace.revision)
            assertEquals("Independent Plan draft must remain at the active revision", plan,
                drafts.loadProject(task.id, live.workspace.revision))
            val conflicts = WorkspaceDraftConflictPolicy.conflicts(context, task.id, live.workspace.revision,
                CreatorDataGate.generation(context),
                WorkspaceDraftConflictPolicy.Editor(WorkspaceDraftConflictPolicy.Owner.LEARNING, outputId = "out"))
            assertTrue("Expected active Plan conflict: $conflicts",
                conflicts.any { it.owner == WorkspaceDraftConflictPolicy.Owner.PLAN })
            // Confirm the edited reflection is journaled before exercising the
            // conflict UI. The separate finish test covers immediate submit.
            compose.waitUntil(15_000L) {
                learning.load(task.id, "out", live.workspace.revision)?.expectation == reflection
            }
            compose.onNodeWithTag("ux051d-save-learning").assertIsDisplayed().assertIsEnabled().performClick()
            try {
                await(hasText("Review other unsaved work"))
            } catch (failure: Throwable) {
                val after = stored(task.id)
                val submitted = learning.load(task.id, "out", live.workspace.revision)
                android.util.Log.e("BacklotOutputQA",
                    "Conflict dialog missing: beforeRev=${live.workspace.revision}, afterRev=${after.workspace.revision}, " +
                        "learningCount=${after.workspace.outputLearnings.size}, submittedRetained=${submitted?.expectation == reflection}, " +
                        "planRetained=${drafts.loadProject(task.id, live.workspace.revision) == plan}", failure)
                val error = compose.onAllNodes(hasTestTag("ux051d-save-error")).fetchSemanticsNodes()
                android.util.Log.e("BacklotOutputQA", "Save feedback: " + error.joinToString { it.config.toString() })
                compose.onRoot(useUnmergedTree = true).printToLog("BacklotOutputQA")
                throw failure
            }
            await(hasText("Plan & Produce · Pending draft at this project revision"))
            assertEquals(before.workspace, stored(task.id).workspace)
            assertEquals(reflection, learning.load(task.id, "out", before.workspace.revision)?.expectation)
            compose.onNode(hasText("MOVE TO EARLIER DRAFTS & CLOSE") and hasClickAction()).performClick()
            await(hasText("WORKING STUDIO"))
            val retained = learning.heldRecords(task.id, "out")
            assertTrue(retained.values.single().contains(reflection))
            assertNull(learning.load(task.id, "out", before.workspace.revision))
            click("ux051d-open-output-learning")
            await(hasTestTag("review-earlier-output-drafts"))
            compose.onNodeWithTag("review-earlier-output-drafts").performClick()
            await(hasText(reflection))
            compose.onNodeWithText("EXPORT ORIGINAL JSON").assertExists()
            compose.onNodeWithText("CLOSE").performClick()
            assertEquals(retained, learning.heldRecords(task.id, "out"))
        }
        assertEquals(before.workspace, stored(task.id).workspace)
        assertEquals(plan, drafts.loadProject(task.id, before.workspace.revision))
    }
}
