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

class WorkingStudioHubJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun await(node: SemanticsMatcher) {
        compose.waitUntil(12_000L) { compose.onAllNodes(node).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun click(node: SemanticsMatcher) {
        await(node)
        compose.onNode(node).performScrollTo().performClick()
    }
    private fun project(status: TaskStatus = TaskStatus.WORKING) = CreatorTask(
        id = "qa-working-studio-" + UUID.randomUUID(), title = "QA Working Studio",
        platform = "YouTube", contentType = "Long-form", dueLabel = "Later", status = status,
        contentDna = CreatorContentDna(creatorModeId = "film_entertainment", archetypeId = "analysis",
            platform = "YouTube", deliveryFormat = "Long-form"),
        workspace = CreatorContentWorkspace(revision = 3L, promise = "QA promise"),
    )
    private fun stored(id: String) = runBlocking { TaskStore(context).load().single { it.id == id } }
    private fun open(task: CreatorTask, action: () -> Unit) {
        val intent = Intent(context, ContentWorkspaceActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ContentWorkspaceActivity.EXTRA_PROJECT_ID, task.id)
        ActivityScenario.launch<ContentWorkspaceActivity>(intent).use {
            await(hasText("WORKING STUDIO"))
            action()
        }
    }

    @Test fun actualHubRetainsAllToolsAndOpensExactWorkflowStageWithoutAdvancing() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project()
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        val template = CreatorWorkflowEngine.templateFor(before)
        open(task) {
            for (tag in listOf("ux051-brief-toggle", "d31-research-entry", "d33-preparation-entry",
                "ux051c-open-creative-board", "cw4-output-craft-entry", "ux051d-open-output-learning")) {
                compose.onNodeWithTag(tag).assertExists()
            }
            for (label in listOf("Plan", "Script", "Publish", "Guide")) {
                compose.onNode(hasText(label) and hasClickAction()).assertExists()
            }
            compose.onAllNodesWithTag("cw3-stage-entry").assertCountEquals(1)
            click(hasTestTag("working-studio-steps"))
            template.stages.forEach { stage ->
                compose.onNodeWithTag("working-studio-stage-" + stage.id).assertExists()
            }
            val target = template.stages.single { it.id == "structure" }
            click(hasTestTag("working-studio-stage-" + target.id))
            await(hasTestTag("cw3-stage-desk"))
            await(hasText(target.label))
        }
        assertEquals(before.workspace, stored(task.id).workspace)
        assertEquals(before.workflowStageIndex, stored(task.id).workflowStageIndex)
    }

    @Test fun skippedHubShowsSavedStageAndBriefRatherThanActiveInstructions() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(TaskStatus.SKIPPED)
        runBlocking { TaskStore(context).save(listOf(task)) }
        val before = stored(task.id)
        open(task) {
            compose.onNodeWithText("SKIPPED · SAVED STEP").assertExists()
            compose.onNodeWithText("VIEW SAVED STAGE").assertExists()
            compose.onAllNodesWithTag("cw3-stage-entry").assertCountEquals(1)
            click(hasTestTag("ux051-brief-toggle"))
            compose.onNodeWithText("VIEW SAVED BRIEF").assertExists()
            click(hasTestTag("ux051-edit-brief"))
            await(hasText("CREATIVE BRIEF · SAVED RECORD"))
            compose.onNodeWithTag("brief-save").assertDoesNotExist()
        }
        assertEquals(before.workspace, stored(task.id).workspace)
        assertEquals(before.workflowStageIndex, stored(task.id).workflowStageIndex)
    }
}
