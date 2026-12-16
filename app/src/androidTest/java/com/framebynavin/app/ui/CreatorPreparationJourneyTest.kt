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

/** Continuous real Activity journey from a created project through the brief,
 * research, script and preparation. No fabricated Compose screens. */
class CreatorPreparationJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun await(node: SemanticsMatcher) {
        compose.waitUntil(15_000L) { compose.onAllNodes(node).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun click(node: SemanticsMatcher, scroll: Boolean = true) {
        await(node)
        val target = compose.onNode(node)
        if (scroll) target.performScrollTo()
        target.assertIsDisplayed().assertIsEnabled().performClick()
    }
    private fun stored(id: String) = runBlocking { TaskStore(context).load().single { it.id == id } }
    private fun nextRevision(id: String, revision: Long): CreatorTask {
        compose.waitUntil(15_000L) { stored(id).workspace.revision > revision }
        return stored(id).also { assertEquals(revision + 1L, it.workspace.revision) }
    }

    @Test fun briefResearchScriptAndPreparationStayConnectedWithoutAdvancingWorkflow() {
        HardeningTestEnvironment.requireCiEmulator()
        val id = "qa-upstream-" + UUID.randomUUID()
        val project = CreatorTask(id = id, title = "QA creative preparation",
            platform = "YouTube", contentType = "Long-form", dueLabel = "Later",
            status = TaskStatus.WORKING,
            contentDna = CreatorContentDna(creatorModeId = "film_entertainment",
                archetypeId = "analysis", platform = "YouTube", deliveryFormat = "Long-form"),
            workspace = CreatorContentWorkspace(revision = 3L, promise = "Original intention",
                references = listOf(CreatorProjectReference(id = "qa-source",
                    label = "Saved QA reference", url = "https://example.org/source")),
                checklist = listOf(CreatorChecklistItem(id = "qa-task", title = "Review the footage")),
                scriptStudio = CreatorScriptStudio(projectId = id, revision = 1L,
                    beats = listOf(CreatorScriptBeat(id = "qa-section", label = "QA section",
                        narration = "Original script body")))))
        runBlocking { TaskStore(context).save(listOf(project)) }
        val before = stored(id)
        val promise = "A precise creative promise"
        val narration = "Revised narration for the same creative promise"
        val notes = "Prepare the sequence in this order"
        val intent = Intent(context, ContentWorkspaceActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ContentWorkspaceActivity.EXTRA_PROJECT_ID, id)
        ActivityScenario.launch<ContentWorkspaceActivity>(intent).use { scenario ->
            await(hasText("WORKING STUDIO"))
            compose.waitForIdle()
            StudioAuditCapture.save("studio-hub", compose)
            click(hasTestTag("ux051-brief-toggle"))
            click(hasTestTag("ux051-edit-brief"))
            await(hasTestTag("brief-promise"))
            compose.waitForIdle()
            StudioAuditCapture.save("creative-brief", compose)
            compose.onNodeWithTag("brief-promise").performScrollTo().performTextReplacement(promise)
            click(hasTestTag("brief-save"), scroll = false)
            val brief = nextRevision(id, before.workspace.revision)
            await(hasText("WORKING STUDIO"))
            assertEquals(promise, brief.workspace.promise)
            assertEquals(before.workspace.references, brief.workspace.references)
            assertEquals(before.workspace.scriptStudio, brief.workspace.scriptStudio)
            assertEquals(before.workspace.checklist, brief.workspace.checklist)

            click(hasTestTag("d31-research-entry"))
            await(hasText("Saved QA reference"))
            compose.onNodeWithText("Saved QA reference").performScrollTo().assertIsDisplayed()
            compose.waitForIdle()
            StudioAuditCapture.save("research-sources", compose)
            click(hasText("Observations") and hasClickAction())
            await(hasText("Scene and craft observations"))
            compose.waitForIdle()
            StudioAuditCapture.save("research-observations", compose)
            click(hasContentDescription("Close") and hasClickAction(), scroll = false)
            click(hasText("DISCARD & CLOSE") and hasClickAction(), scroll = false)
            await(hasText("WORKING STUDIO"))
            assertEquals(brief.workspace, stored(id).workspace)

            click(hasText("Script") and hasClickAction())
            click(hasTestTag("d32-project-context"))
            await(hasText(promise))
            click(hasText("Close", ignoreCase = true) and hasClickAction(), scroll = false)
            click(hasText("Write") and hasClickAction())
            await(hasTestTag("d32-write-primary"))
            compose.waitForIdle()
            compose.onNodeWithTag("d32-write-primary").performScrollTo().assertIsDisplayed()
            StudioAuditCapture.save("script-write", compose)
            compose.onNodeWithTag("d32-write-primary").performScrollTo().performTextReplacement(narration)
            click(hasText("SAVE") and hasClickAction(), scroll = false)
            val scripted = nextRevision(id, brief.workspace.revision)
            await(hasText("WORKING STUDIO"))
            assertEquals(narration, scripted.workspace.scriptStudio?.beats?.single()?.narration)
            assertEquals(promise, scripted.workspace.promise)
            assertEquals(brief.workspace.references, scripted.workspace.references)

            click(hasTestTag("d33-preparation-entry"))
            await(hasTestTag("d33-preparation-desk"))
            compose.waitForIdle()
            StudioAuditCapture.save("preparation", compose)
            click(hasTestTag("d33-edit-stage-structure"))
            await(hasTestTag("cw3-stage-desk"))
            compose.waitForIdle()
            StudioAuditCapture.save("preparation-stage", compose)
            val stageNotes = compose.onNodeWithTag("cw3-stage-notes").performScrollTo().assertIsDisplayed()
            stageNotes.performTextReplacement(notes)
            stageNotes.assertTextContains(notes)
            val stageSave = compose.onNodeWithTag("cw3-save-stage").assertIsDisplayed().assertIsEnabled()
            compose.waitForIdle()
            stageSave.performTouchInput { click() }
            val staged = try {
                nextRevision(id, scripted.workspace.revision)
            } catch (failure: Throwable) {
                runCatching { StudioAuditCapture.save("preparation-stage-save-failure", compose) }
                throw failure
            }
            await(hasTestTag("d33-preparation-desk"))
            val template = CreatorWorkflowEngine.templateFor(staged)
            assertEquals(notes, CreatorStageWorkPolicy.find(staged.workspace, template.id, "structure")?.notes)
            assertEquals(scripted.workspace, staged.workspace.copy(revision = scripted.workspace.revision,
                stageWork = scripted.workspace.stageWork))

            click(hasText("Tasks") and hasClickAction(), scroll = false)
            click(hasTestTag("d33-edit-tasks"))
            click(hasText("Status: To do · change") and hasClickAction())
            click(hasTestTag("d33-save-tasks"), scroll = false)
            val prepared = nextRevision(id, staged.workspace.revision)
            await(hasTestTag("d33-preparation-desk"))
            await(hasText("0 to do · 1 done · 0 skipped"))
            compose.waitForIdle()
            StudioAuditCapture.save("preparation-tasks", compose)
            assertEquals(CreatorChecklistStatus.DONE, prepared.workspace.checklist.single().status)
            assertEquals(staged.workspace, prepared.workspace.copy(revision = staged.workspace.revision,
                checklist = staged.workspace.checklist))
            assertEquals(before.workflowStageIndex, prepared.workflowStageIndex)
            assertEquals(before.publishedAtMillis, prepared.publishedAtMillis)
            scenario.recreate()
            await(hasTestTag("d33-preparation-desk"))
            assertEquals(prepared.workspace, stored(id).workspace)
        }
    }
}
